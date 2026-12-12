package fi.gtrxac.discord;

import java.io.*;
import java.util.*;
import javax.microedition.io.*;
import javax.microedition.rms.*;
import javax.microedition.lcdui.Font;
import fi.gtrxac.bluewap.*;
import fi.gtrxac.bluewap.ui.*;
import fi.gtrxac.discord.util.*;

public class Settings implements RecordIOImpl {
    /**
     * Global font size preset used by the UI framework.
     */
    public static int fontSize = Font.SIZE_SMALL;
    
    /**
     * Whether to fetch paired BT device names. On some devices this is instant,
     * while on some this may freeze the app for e.g. up to 10 seconds per device.
     * This gets automatically disabled if fetching takes too long.
     */
    public static boolean getPairedDeviceNames = true;

    /**
     * MAC address - name mappings of Bluetooth devices
     */
    public static Hashtable deviceNameCache = new Hashtable();

    /**
     * Device vendor ID used in Discord X-Super-Properties header (persistent random UUID for each device)
     */
    public static String deviceVendorID = DiscordUtil.generateRandomUUID();

    /**
     * Use light UI theme instead of dark theme.
     * This may be reworked later if/when more themes are added.
     */
    public static boolean lightTheme = false;

    /**
     * Show square avatars/profile pictures in chats instead of circular ones.
     */
    public static boolean squareAvatars = false;

    /**
     * Use 12-hour AM/PM time format in message timestamps instead of 24-hour.
     */
    public static boolean use12hTime = false;

    /**
     * How many messages to load per page.
     */
    public static int messageLoadCount = 20;

    /**
     * When going to a message sending screen, send the typing indicator to show others that you are typing. 
     */
    public static boolean sendTypingIndicator = true;

    /**
     * Render Unicode and custom emoji as inline images.
     * Disabling this also removes the emoji sprite sheet from memory.
     */
    public static boolean showEmojis = true;

    /**
     * Poll Discord in the background and send system notifications through the
     * optional native Symbian agent. On by default; the settings screen can
     * still turn it off.
     */
    public static boolean notificationsEnabled = true;

    /**
     * Version of the notification defaults. A record written before version 1
     * stored "off" as the initial value, so upgrading has to turn notifications
     * on once; from then on the user's own choice is preserved.
     */
    private static int notificationDefaults = 1;

    /** Minutes between two background checks (1, 5 or 15). */
    // Five minutes: every poll wakes the radio, so a short default drains the
    // battery. Users who want faster alerts can pick 1 minute in Settings.
    public static int notificationIntervalMinutes = 5;

    /** Which events produce a notification. */
    public static boolean notifyDMs = true;
    public static boolean notifyMentions = true;
    public static String aliasUser = "";
    
    public void readData(DataInputStream dis) throws IOException {
        int numAccounts = dis.readInt();

        if (numAccounts > 0) {
            Accounts.list = new Vector();

            for (int i = 0; i < numAccounts; i++) {
                Accounts.list.addElement(new Account(dis));
            }

            int activeAccount = dis.readInt();
            Accounts.setActive(activeAccount);
        }

        fontSize = validFontSize(dis.readUnsignedByte());
        getPairedDeviceNames = dis.readBoolean();

        int deviceNameCount = dis.readInt();
        deviceNameCache = new Hashtable(deviceNameCount);

        for (int i = 0; i < deviceNameCount; i++) {
            deviceNameCache.put(dis.readUTF(), dis.readUTF());
        }

        deviceVendorID = dis.readUTF();
        lightTheme = dis.readBoolean();
        squareAvatars = dis.readBoolean();
        use12hTime = dis.readBoolean();
        messageLoadCount = dis.readUnsignedByte();
        sendTypingIndicator = dis.readBoolean();

        // Added in the Resymbian fork; old settings records simply end here.
        try {
            showEmojis = dis.readBoolean();
        }
        catch (IOException e) {
            showEmojis = true;
        }

        // Background notifications were added later. Missing fields mean an
        // older settings record, so keep the defaults above.
        try {
            notificationsEnabled = dis.readBoolean();
            notificationIntervalMinutes =
                validNotificationInterval(dis.readUnsignedByte());
            notifyDMs = dis.readBoolean();
            notifyMentions = dis.readBoolean();
        }
        catch (IOException e) {}

        try {
            notificationDefaults = dis.readUnsignedByte();
        }
        catch (IOException e) {
            notificationDefaults = 0;
        }

        if (notificationDefaults < 1) {
            notificationsEnabled = true;
            notificationDefaults = 1;
        }

        try {
            aliasUser = dis.readUTF();
        }
        catch (IOException e) {
            aliasUser = "";
        }
    }

    /**
     * A settings record written by another build (or damaged) can carry a font
     * size that Font.getFont rejects with an IllegalArgumentException. That
     * used to kill the MIDlet in the Settings static initializer before any UI
     * existed, so an upgrade appeared to brick the app. Fall back to the
     * default instead of trusting the stored byte.
     */
    private static int validFontSize(int size) {
        if (size == Font.SIZE_SMALL || size == Font.SIZE_MEDIUM
                || size == Font.SIZE_LARGE) {
            return size;
        }
        return Font.SIZE_SMALL;
    }

    private static int validNotificationInterval(int minutes) {
        if (minutes == 1 || minutes == 5 || minutes == 15) {
            return minutes;
        }
        return 1;
    }

    public void writeData(DataOutputStream dos) throws IOException {
        dos.writeInt(Accounts.list.size());

        for (int i = 0; i < Accounts.list.size(); i++) {
            Account acc = (Account) Accounts.list.elementAt(i);
            acc.writeSaveData(dos);
        }

        dos.writeInt(Accounts.getActiveIndex());

        dos.writeByte(fontSize);
        dos.writeBoolean(getPairedDeviceNames);

        dos.writeInt(deviceNameCache.size());

        for (Enumeration e = deviceNameCache.keys(); e.hasMoreElements(); ) {
            String key = (String) e.nextElement();
            String value = (String) deviceNameCache.get(key);
            dos.writeUTF(key);
            dos.writeUTF(value);
        }

        dos.writeUTF(deviceVendorID);
        dos.writeBoolean(lightTheme);
        dos.writeBoolean(squareAvatars);
        dos.writeBoolean(use12hTime);
        dos.writeByte(messageLoadCount);
        dos.writeBoolean(sendTypingIndicator);
        dos.writeBoolean(showEmojis);
        dos.writeBoolean(notificationsEnabled);
        dos.writeByte(notificationIntervalMinutes);
        dos.writeBoolean(notifyDMs);
        dos.writeBoolean(notifyMentions);
        dos.writeByte(notificationDefaults);
        dos.writeUTF(aliasUser != null ? aliasUser : "");
    }

    /** Normalized alias (trimmed, without leading @), or null if unset. */
    public static String normalizedAlias() {
        if (aliasUser == null) return null;
        String clean = aliasUser.trim();
        while (clean.startsWith("@")) clean = clean.substring(1).trim();
        return clean.length() > 0 ? clean : null;
    }

    private Settings() {}
    private static Settings instance = new Settings();

    public static void save() {
        RecordIO.save("a", instance);
        refresh();
    }

    public static void load() {
        RecordIO.load("a", instance);
        refresh();
    }

    /**
     * Reset variables that are dependent on any settings.
     */
    public static void refresh() {
        Fonts.loadFonts(fontSize);
        Theme.load();
        AppCanvas.setTimeFormat(use12hTime);
        IconManager.reset();
        if (!showEmojis) EmojiData.unloadSheet();
    }

    static {
        load();
    }
}