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
    private static boolean loaded;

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

    /** True when a note for this channel must be suppressed. */
    public static boolean isMuted(String channelID, String guildID) {
        return isChannelMuted(channelID) || isGuildMuted(guildID);
    }

    public static synchronized void toggleChannel(String channelID) {
        if (channelID == null) return;

        if (channels.containsKey(channelID)) channels.remove(channelID);
        else channels.put(channelID, "");

        save();
    }

    public static synchronized void toggleGuild(String guildID) {
        if (guildID == null) return;

        if (guilds.containsKey(guildID)) guilds.remove(guildID);
        else guilds.put(guildID, "");

        save();
    }
}
