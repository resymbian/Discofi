package fi.gtrxac.discord;

import cc.nnproject.json.JSONArray;
import fi.gtrxac.bluewap.Util;
import fi.gtrxac.bluewap.ui.AppBase;
import fi.gtrxac.bluewap.ui.Screen;
import fi.gtrxac.discord.model.*;
import java.util.*;

/**
 * Keeps the server list and every channel list up to date without a gateway.
 *
 * The chat has its own short-interval refresher, but the server/channel badges
 * used to be computed only when a screen was first populated: a guild whose
 * channels were cached never saw a new last_message_id, new channels only
 * appeared after Options > Refresh, and the unread numbers stayed at zero.
 *
 * This thread runs while the MIDlet is alive, including while it is in the
 * background, and does two things over REST:
 *
 *   1. refetches /guilds/ID/channels for every joined server, which updates
 *      each channel's last_message_id and the cached channel list;
 *   2. asks UnreadCounter for the per-channel message and mention totals.
 *
 * Requests are spaced out and one failed guild never stops the others.
 */
public class UnreadRefreshThread extends Thread {
    /** Foreground: badges stay current while the user is looking at them. */
    private static final int INTERVAL_MS = 30000;
    /**
     * Background: each pass is a request per server and a radio wake-up, and
     * nobody is looking at the badges. Five minutes is plenty for alerts.
     */
    private static final int BACKGROUND_INTERVAL_MS = 300000;
    private static final int GUILD_GAP_MS = 300;

    private static UnreadRefreshThread instance;
    private volatile boolean wake;

    public static synchronized void startThread() {
        if (instance != null) return;

        instance = new UnreadRefreshThread();
        instance.start();
    }

    /** Refresh now, e.g. when the MIDlet comes back to the foreground. */
    public static void wakeUp() {
        UnreadRefreshThread thread = instance;
        if (thread != null) {
            thread.wakeNow();
        }
        else {
            startThread();
        }
    }

    private synchronized void wakeNow() {
        wake = true;
        notifyAll();
    }

    public void run() {
        while (AppBase.isRunning()) {
            wake = false;

            try {
                refresh();
            }
            catch (Throwable t) {
                // A single broken response must not kill the thread.
                t.printStackTrace();
            }

            // One blocking wait per pass rather than a wake-up every second.
            // wakeUp() and the end of the MIDlet both notify this monitor.
            long interval = App.foreground ? INTERVAL_MS : BACKGROUND_INTERVAL_MS;
            long next = System.currentTimeMillis() + interval;
            synchronized (this) {
                while (AppBase.isRunning() && !wake) {
                    long left = next - System.currentTimeMillis();
                    if (left <= 0) break;
                    try {
                        wait(left);
                    }
                    catch (InterruptedException ignored) {}
                }
            }
        }
    }

    private void refresh() {
        Account acc = Accounts.getActive();
        if (acc == null || acc.token == null || acc.token.length() == 0) return;

        if (acc.username == null) {
            try {
                acc.fetchUserProfile();
            }
            catch (Throwable ignored) {}
        }

        Vector guilds;
        try {
            guilds = acc.getGuilds(false);
        }
        catch (DiscordException e) {
            e.printStackTrace();
            return;
        }

        for (int i = 0; i < guilds.size(); i++) {
            if (!AppBase.isRunning()) return;

            Guild guild = (Guild) guilds.elementAt(i);

            try {
                JSONArray channelsJson = (JSONArray) acc.fetchJSON(
                        "/guilds/" + guild.id + "/channels");
                Vector categories = HTTPThread.parseGuildChannels(channelsJson);

                acc.channelCache.set(guild.id, categories);
                UnreadStore.updateGuildChannels(guild.id, categories);
                // Counting walks every unread channel with one request each.
                // In the background that is the expensive part and nobody sees
                // the numbers, so it waits until the app is in front again.
                if (App.foreground) UnreadCounter.requestGuild(guild);
            }
            catch (Throwable t) {
                t.printStackTrace();
            }

            Util.sleep(GUILD_GAP_MS);
        }

        // DM badges use the same local read state; refreshing the DM list is
        // what brings their last_message_id (and therefore the number) forward.
        try {
            Vector dms = acc.getDMChannels(true);
            for (int i = 0; i < dms.size(); i++) {
                DMChannel dm = (DMChannel) dms.elementAt(i);
                UnreadStore.setLastMessageID(dm, dm.lastMessageID);
                if (App.foreground && UnreadStore.hasUnread(dm)) {
                    UnreadCounter.request(dm, null);
                }
            }
        }
        catch (Throwable t) {
            t.printStackTrace();
        }

        refreshVisibleScreen();
        App.repaint();
    }

    private static void refreshVisibleScreen() {
        Screen current = AppBase.getCurrentScreen();

        if (current instanceof MainScreen) {
            ((MainScreen) current).refreshFromBackground();
        }
        else if (current instanceof ChannelListScreen) {
            ((ChannelListScreen) current).refreshFromBackground();
        }
    }
}
