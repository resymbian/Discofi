package fi.gtrxac.discord;

import java.io.*;
import java.util.*;
import javax.microedition.rms.*;

/**
 * Local mute list for chats and servers.
 *
 * Discord's REST notifications are produced by NotificationPoller, so the
 * filter has to live where the poller can see it. The list is kept in RMS so a
 * restart keeps the user's choices. A muted server silences every channel in
 * that guild; a muted channel silences only that conversation.
 */
public final class MuteStore {
    private static final String RMS_NAME = "mutes";

    private static final Hashtable channels = new Hashtable();
    private static final Hashtable guilds = new Hashtable();
    /** Muted except for messages that mention the user (or a role they have). */
    private static final Hashtable mentionChannels = new Hashtable();
    private static final Hashtable mentionGuilds = new Hashtable();
    private static boolean loaded;

    public static final int MODE_OFF = 0;
    public static final int MODE_ALL = 1;
    public static final int MODE_MENTIONS = 2;

    private MuteStore() {}

    public static synchronized void init() {
        if (loaded) return;
        loaded = true;
        load();
    }

    private static void load() {
        RecordStore rms = null;
        try {
            rms = RecordStore.openRecordStore(RMS_NAME, true);
            if (rms.getNumRecords() < 1) return;

            byte[] data = rms.getRecord(1);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));

            int numChannels = in.readInt();
            for (int i = 0; i < numChannels; i++) {
                channels.put(Long.toString(in.readLong()), "");
            }

            int numGuilds = in.readInt();
            for (int i = 0; i < numGuilds; i++) {
                guilds.put(Long.toString(in.readLong()), "");
            }

            // Added later; an older record simply ends here.
            try {
                int numMentionChannels = in.readInt();
                for (int i = 0; i < numMentionChannels; i++) {
                    mentionChannels.put(Long.toString(in.readLong()), "");
                }

                int numMentionGuilds = in.readInt();
                for (int i = 0; i < numMentionGuilds; i++) {
                    mentionGuilds.put(Long.toString(in.readLong()), "");
                }
            }
            catch (Exception ignored) {}
        }
        catch (Exception e) {
            e.printStackTrace();
        }
        finally {
            if (rms != null) {
                try { rms.closeRecordStore(); } catch (Exception e) {}
            }
        }
    }

    private static void save() {
        RecordStore rms = null;
        try {
            ByteArrayOutputStream bytes =
                new ByteArrayOutputStream((channels.size() + guilds.size()) * 8 + 8);
            DataOutputStream out = new DataOutputStream(bytes);

            out.writeInt(channels.size());
            for (Enumeration e = channels.keys(); e.hasMoreElements(); ) {
                out.writeLong(Long.parseLong((String) e.nextElement()));
            }

            out.writeInt(guilds.size());
            for (Enumeration e = guilds.keys(); e.hasMoreElements(); ) {
                out.writeLong(Long.parseLong((String) e.nextElement()));
            }

            out.writeInt(mentionChannels.size());
            for (Enumeration e = mentionChannels.keys(); e.hasMoreElements(); ) {
                out.writeLong(Long.parseLong((String) e.nextElement()));
            }

            out.writeInt(mentionGuilds.size());
            for (Enumeration e = mentionGuilds.keys(); e.hasMoreElements(); ) {
                out.writeLong(Long.parseLong((String) e.nextElement()));
            }

            byte[] data = bytes.toByteArray();
            rms = RecordStore.openRecordStore(RMS_NAME, true);

            if (rms.getNumRecords() >= 1) {
                rms.setRecord(1, data, 0, data.length);
            }
            else {
                rms.addRecord(data, 0, data.length);
            }
        }
        catch (Exception e) {
            e.printStackTrace();
        }
        finally {
            if (rms != null) {
                try { rms.closeRecordStore(); } catch (Exception e) {}
            }
        }
    }

    public static boolean isChannelMuted(String channelID) {
        return channelID != null && channels.containsKey(channelID);
    }

    public static boolean isGuildMuted(String guildID) {
        return guildID != null && guilds.containsKey(guildID);
    }

    public static boolean isChannelMentionsOnly(String channelID) {
        return channelID != null && mentionChannels.containsKey(channelID);
    }

    public static boolean isGuildMentionsOnly(String guildID) {
        return guildID != null && mentionGuilds.containsKey(guildID);
    }

    /** True when a note for this channel must be suppressed entirely. */
    public static boolean isMuted(String channelID, String guildID) {
        return isChannelMuted(channelID) || isGuildMuted(guildID);
    }

    /** True when this channel only notifies for mentions. */
    public static boolean isMentionsOnly(String channelID, String guildID) {
        return isChannelMentionsOnly(channelID) || isGuildMentionsOnly(guildID);
    }

    public static int channelMode(String channelID) {
        if (isChannelMuted(channelID)) return MODE_ALL;
        if (isChannelMentionsOnly(channelID)) return MODE_MENTIONS;
        return MODE_OFF;
    }

    public static int guildMode(String guildID) {
        if (isGuildMuted(guildID)) return MODE_ALL;
        if (isGuildMentionsOnly(guildID)) return MODE_MENTIONS;
        return MODE_OFF;
    }

    public static synchronized void setChannelMode(String channelID, int mode) {
        if (channelID == null) return;

        channels.remove(channelID);
        mentionChannels.remove(channelID);
        if (mode == MODE_ALL) channels.put(channelID, "");
        else if (mode == MODE_MENTIONS) mentionChannels.put(channelID, "");

        save();
    }

    public static synchronized void setGuildMode(String guildID, int mode) {
        if (guildID == null) return;

        guilds.remove(guildID);
        mentionGuilds.remove(guildID);
        if (mode == MODE_ALL) guilds.put(guildID, "");
        else if (mode == MODE_MENTIONS) mentionGuilds.put(guildID, "");

        save();
    }

    /** Cycle all -> off, used by the existing one-tap toggle. */
    public static synchronized void toggleChannel(String channelID) {
        setChannelMode(channelID,
            isChannelMuted(channelID) ? MODE_OFF : MODE_ALL);
    }

    public static synchronized void toggleGuild(String guildID) {
        setGuildMode(guildID, isGuildMuted(guildID) ? MODE_OFF : MODE_ALL);
    }
}
