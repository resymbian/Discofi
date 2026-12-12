package fi.gtrxac.discord;

import cc.nnproject.json.*;
import fi.gtrxac.bluewap.ui.AppBase;
import fi.gtrxac.bluewap.ui.Screen;
import fi.gtrxac.discord.model.*;
import java.util.*;

/**
 * Counts unread messages and mentions per channel.
 *
 * Discord sends read-state totals only over the gateway, which this client
 * does not have, so the count is measured: one REST request per channel that
 * has something newer than the locally stored last-read ID, over the same
 * "messages after" page the chat itself would load. The result is cached for a
 * minute, and the work is done on a single background thread so opening a
 * server never blocks on it.
 *
 * A mention is a message that mentions the account, mentions @everyone, names
 * one of the account's roles, or replies to one of the account's messages.
 * Direct messages count every unread message as a mention, which is what the
 * red badge means in the DM tab.
 */
public class UnreadCounter implements Runnable {
    /** Counts older than this are fetched again. */
    private static final long FRESH_MILLIS = 20000L;
    /** One page is enough to show a useful number without hogging the link. */
    private static final int PAGE = 100;

    private static final Object LOCK = new Object();
    private static UnreadCounter instance;

    private static final class Job {
        final Channel channel;
        final String guildID;

        Job(Channel channel, String guildID) {
            this.channel = channel;
            this.guildID = guildID;
        }
    }

    private final Vector queue = new Vector();
    private final Hashtable queued = new Hashtable();
    private final Hashtable roleCache = new Hashtable();
    private volatile boolean running = true;

    private UnreadCounter() {}

    private static synchronized UnreadCounter ensure() {
        if (instance == null) {
            instance = new UnreadCounter();
            Thread t = new Thread(instance);
            t.start();
        }
        return instance;
    }

    /** Queue one channel; cheap and safe to call from any thread. */
    public static void request(Channel channel, String guildID) {
        if (channel == null || channel.id == null) return;

        synchronized (LOCK) {
            UnreadCounter counter = ensure();
            synchronized (counter.queued) {
                if (counter.queued.containsKey(channel.id)) return;
                // Keep a bounded queue large enough for multi-server accounts.
                if (counter.queued.size() >= 400) return;
                counter.queued.put(channel.id, channel.id);
                counter.queue.addElement(new Job(channel, guildID));
                // Wake the worker if it is parked in run(), instead of making
                // it poll for work.
                counter.queued.notifyAll();
            }
        }
    }

    /** Queue every channel of a server that currently shows as unread. */
    public static void requestGuild(Guild guild) {
        if (guild == null) return;

        Vector channels = UnreadStore.getGuildChannels(guild.id);
        if (channels == null) return;

        for (int i = 0; i < channels.size(); i++) {
            Channel channel = (Channel) channels.elementAt(i);
            UnreadStore.applyLastMessageID(channel);
            if (UnreadStore.hasUnread(channel)) {
                request(channel, guild.id);
            }
        }
    }

    public void run() {
        // Resolving the account's own ID once makes mention and reply checks a
        // string comparison instead of a second request per message.
        try {
            Account acc = Accounts.getActive();
            if (acc != null && acc.selfID == null) acc.fetchUserProfile();
        }
        catch (Throwable ignored) {}

        while (running) {
            Job job = null;

            synchronized (queued) {
                if (queue.size() > 0) {
                    job = (Job) queue.elementAt(0);
                    queue.removeElementAt(0);
                }
                else {
                    // Park until request() notifies us. The timeout only
                    // lets the loop notice that it has been stopped.
                    try {
                        queued.wait(60000);
                    }
                    catch (InterruptedException ignored) {}
                }
            }

            if (job == null) continue;

            try {
                count(job);
            }
            catch (Throwable t) {
                t.printStackTrace();
            }
            finally {
                synchronized (queued) {
                    queued.remove(job.channel.id);
                }
            }

            // Space out the requests so a server with many unread channels
            // does not trip Discord's per-route rate limit.
            sleep(250);

            App.repaint();
            refreshVisibleLists();
        }
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        }
        catch (InterruptedException e) {}
    }

    private void count(Job job) throws DiscordException {
        Account acc = Accounts.getActive();
        Channel channel = job.channel;

        if (acc == null || channel == null) return;

        // The user may have read the channel while this job waited in line.
        UnreadStore.applyLastMessageID(channel);
        if (!UnreadStore.hasUnread(channel)) {
            UnreadStore.clearCounts(channel.id);
            return;
        }

        if (UnreadStore.countsAreFresh(channel.id, FRESH_MILLIS)) return;

        long lastRead = UnreadStore.getLastRead(channel.id);
        JSONArray messages = fetchAfter(acc, channel.id, lastRead);

        int unread = messages.size();
        boolean direct = channel instanceof DMChannel;
        int mentions = 0;

        for (int i = 0; i < unread; i++) {
            try {
                JSONObject message = messages.getObject(i);
                if (direct || isMention(message, job.guildID)) mentions++;
            }
            catch (Throwable ignored) {}
        }

        UnreadStore.setCounts(channel.id, unread, mentions);
    }

    /**
     * Fetch the messages newer than {@code lastRead}.
     *
     * Counting a whole server fires one request per channel in quick
     * succession, and a single 429 or a dropped connection used to leave that
     * channel without a number until the next launch. Retry twice before
     * giving up, with a pause between attempts.
     */
    private static JSONArray fetchAfter(Account acc, String channelID, long lastRead)
            throws DiscordException {
        DiscordException last = null;

        for (int attempt = 0; attempt < 3; attempt++) {
            if (attempt > 0) sleep(1500L * attempt);

            try {
                return (JSONArray) acc.fetchJSON(
                        "/channels/" + channelID + "/messages?after=" + lastRead
                                + "&limit=" + PAGE);
            }
            catch (DiscordException e) {
                last = e;
            }
            catch (Exception e2) {
                last = new DiscordException(e2);
            }
        }

        throw last;
    }

    /**
     * Whether a raw message object mentions the active account. Deliberately
     * JSON-level: building a full Message for every fetched row would cost far
     * more heap than this needs.
     */
    private boolean isMention(JSONObject message, String guildID) {
        Account acc = Accounts.getActive();
        if (acc == null || acc.selfID == null) return false;

        String authorID = authorID(message);
        if (acc.selfID.equals(authorID)) return false;

        try {
            if (message.getBoolean("mention_everyone", false)) return true;
        }
        catch (Throwable ignored) {}

        if (containsID(message, "mentions", acc.selfID)) return true;

        // A reply to one of my messages is a mention for notification purposes
        // even when Discord itself does not add it to the mentions list.
        try {
            JSONObject reply = message.getObject("referenced_message");
            if (reply != null && acc.selfID.equals(authorID(reply))) return true;
        }
        catch (Throwable ignored) {}

        String alias = Settings.normalizedAlias();
        if (alias != null && isAliasMention(message, alias)) return true;

        // Role mentions only become visible once the account's roles in that
        // server are known. The result is cached per server for this session.
        if (guildID != null) {
            Vector roles = rolesFor(guildID);
            if (roles != null && roles.size() > 0) {
                try {
                    JSONArray mentioned = message.getArray("mention_roles");
                    for (int i = 0; i < mentioned.size(); i++) {
                        Object role = mentioned.get(i);
                        if (role != null && roles.indexOf(role.toString()) >= 0) {
                            return true;
                        }
                    }
                }
                catch (Throwable ignored) {}
            }
        }
        return false;
    }

    private static String authorID(JSONObject message) {
        try {
            return message.getObject("author").getString("id", null);
        }
        catch (Throwable e) {
            return null;
        }
    }

    /**
     * Whether a raw message mentions or replies to the configured alias user
     * (by user ID, username, global_name, or @alias in text).
     */
    public static boolean isAliasMention(JSONObject message, String alias) {
        if (message == null || alias == null || alias.length() == 0) return false;
        String lower = alias.toLowerCase();

        try {
            JSONArray list = message.getArray("mentions");
            for (int i = 0; i < list.size(); i++) {
                if (userMatches(list.getObject(i), alias, lower)) return true;
            }
        }
        catch (Throwable ignored) {}

        try {
            JSONObject reply = message.getObject("referenced_message");
            if (reply != null && userMatches(reply.getObject("author"), alias, lower)) {
                return true;
            }
        }
        catch (Throwable ignored) {}

        try {
            String content = message.getString("content", null);
            if (content != null && content.toLowerCase().indexOf("@" + lower) >= 0) {
                return true;
            }
        }
        catch (Throwable ignored) {}

        return false;
    }

    private static boolean userMatches(JSONObject user, String alias, String lowerAlias) {
        if (user == null) return false;
        String id = user.getString("id", null);
        if (id != null && id.equals(alias)) return true;
        String username = user.getString("username", null);
        if (username != null && username.toLowerCase().equals(lowerAlias)) return true;
        String globalName = user.getString("global_name", null);
        if (globalName != null && globalName.toLowerCase().equals(lowerAlias)) return true;
        return false;
    }

    private static boolean containsID(JSONObject message, String key, String id) {
        try {
            JSONArray list = message.getArray(key);
            for (int i = 0; i < list.size(); i++) {
                JSONObject item = list.getObject(i);
                if (id.equals(item.getString("id", null))) return true;
            }
        }
        catch (Throwable ignored) {}
        return false;
    }

    private Vector rolesFor(String guildID) {
        if (roleCache.containsKey(guildID)) {
            return (Vector) roleCache.get(guildID);
        }

        Vector roles = new Vector();
        try {
            Account acc = Accounts.getActive();
            if (acc != null) {
                JSONObject member = (JSONObject) acc.fetchJSON(
                        "/guilds/" + guildID + "/members/@me");
                JSONArray list = member.getArray("roles");
                for (int i = 0; i < list.size(); i++) {
                    roles.addElement(list.getString(i));
                }
            }
        }
        catch (Throwable ignored) {}

        roleCache.put(guildID, roles);
        return roles;
    }

    /** Repaint already happens; this refreshes the loaded item objects too. */
    private static void refreshVisibleLists() {
        try {
            Screen current = AppBase.getCurrentScreen();
            if (current instanceof ChannelListScreen) {
                ((ChannelListScreen) current).updateUnreadIndicators();
            }
            else if (current instanceof MainScreen) {
                ((MainScreen) current).updateUnreadIndicators();
            }
        }
        catch (Throwable ignored) {}
    }
}
