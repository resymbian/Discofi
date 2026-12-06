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
    private static final int INTERVAL_MS = 30000;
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
            thread.wake = true;
        }
        else {
            startThread();
        }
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

            long next = System.currentTimeMillis() + INTERVAL_MS;
            while (AppBase.isRunning() && !wake && System.currentTimeMillis() < next) {
                Util.sleep(1000);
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
                UnreadCounter.requestGuild(guild);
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
                if (UnreadStore.hasUnread(dm)) {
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
