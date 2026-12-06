package fi.gtrxac.discord;

import fi.gtrxac.discord.model.*;
import java.util.*;
import fi.gtrxac.bluewap.ui.*;
import fi.gtrxac.bluewap.*;
import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;

public class MainScreen extends TabbedListScreen implements CommandListener, ListViewItemListener {
    public static final int CMD_QUIT = 1;
    public static final int CMD_REFRESH = 2;
    public static final int CMD_SETTINGS = 3;
    public static final int CMD_LOG_OUT = 4;
    public static final int CMD_CLEAN_VIDEOS = 5;
    public static final int CMD_MUTE = 6;
    public static final int CMD_MUTE_MENTIONS = 7;
    public static final int CMD_MARK_READ = 8;
    public static final int CMD_QUIT_PROMPT_YES = 100;
    public static final int CMD_QUIT_PROMPT_NO = 101;

    public static final int TAB_GUILDS = 0;
    public static final int TAB_DMS = 1;
    public static final int TAB_INBOX = 2;

    private Account acc;
    private ListView guildsTab;
    private ListView dmsTab;
    private ListView inboxTab;

    private boolean dmsTabNeedsLoad = true;
    private boolean inboxTabNeedsLoad = true;

    public MainScreen() {
        super();
        setTitle(null);

        acc = Accounts.getActive();

        createGuildsTab();
        createDmsTab();
        createInboxTab();

        addTab("Servers", "Serv.", guildsTab);
        addTab("DMs", dmsTab);
        addTab("Inbox", inboxTab);

        setCommandListener(this);
        addCommand(new Command("Quit", Command.EXIT, CMD_QUIT));
        addCommand(new Command("Refresh", Command.SCREEN, CMD_REFRESH));
        addCommand(new Command("Settings", Command.SCREEN, CMD_SETTINGS));
        addCommand(new Command("Log out", Command.SCREEN, CMD_LOG_OUT));
        addCommand(new Command("Borrar vídeos", Command.SCREEN,
            CMD_CLEAN_VIDEOS));
        addCommand(new Command("Mute/unmute", Command.SCREEN, CMD_MUTE));
        addCommand(new Command("Mute except mentions", Command.SCREEN,
            CMD_MUTE_MENTIONS));
        addCommand(new Command("Mark as read", Command.SCREEN,
            CMD_MARK_READ));
    }

    private void createGuildsTab() {
        guildsTab = new ListView();
        guildsTab.setItemListener(this);

        if (acc.guildsAvailable()) {
            try {
                Vector guilds = acc.getGuilds(false);
                populateGuildsTab(guilds);
            }
            catch (DiscordException e) {
                e.show();
            }
        }
        else {
            guildsTab.addItem(new LoadingItem());
            fetchTabData(HTTPThread.ACTION_FETCH_GUILDS);
        }
    }

    private void createDmsTab() {
        dmsTab = new ListView();
        dmsTab.setItemListener(this);

        if (acc.dmChannelsAvailable()) {
            try {
                Vector dmChannels = acc.getDMChannels(false);
                populateDMsTab(dmChannels);
                dmsTabNeedsLoad = false;
            }
            catch (DiscordException e) {
                e.show();
            }
        }
        // If tab data is unavailable, it is only fetched when the tab is selected
    }

    private void createInboxTab() {
        inboxTab = new ListView(0, Fonts.height/4);
        inboxTab.setItemListener(this);
        // Tab data is only fetched when the tab is selected
    }

    public void populateGuildsTab(Vector guilds) {
        guildsTab.removeAllItems();
        guildsTab.addItem(new BlankItem(0));

        for (int i = 0; i < guilds.size(); i++) {
            Guild g = (Guild) guilds.elementAt(i);
            ListItem item = new ListItem(g.getName(), g);
            item.unread = UnreadStore.guildHasUnread(g);
            item.unreadCount = UnreadStore.guildUnreadCount(g);
            item.mentionCount = UnreadStore.guildMentionCount(g);
            if (item.unread) UnreadCounter.requestGuild(g);
            guildsTab.addItem(item);
        }
        UnreadRefreshThread.wakeUp();
    }

    public void populateDMsTab(Vector dmChannels) {
        dmsTab.removeAllItems();
        dmsTab.addItem(new BlankItem(0));

        for (int i = 0; i < dmChannels.size(); i++) {
            DMChannel c = (DMChannel) dmChannels.elementAt(i);
            UnreadStore.applyLastMessageID(c);
            ListItem item = new ListItem(c.getName(), c);
            item.unread = UnreadStore.hasUnread(c);
            item.unreadCount = UnreadStore.getUnreadCount(c);
            // Every unread DM is a red badge, as if it were a mention.
            item.mentionCount = item.unread ? item.unreadCount : 0;
            if (item.unread) UnreadCounter.request(c, null);
            dmsTab.addItem(item);
        }
    }

    public void populateInboxTab(Vector inbox) {
        inboxTab.removeAllItems();

        for (int i = 0; i < inbox.size(); i++) {
            Message m = (Message) inbox.elementAt(i);
            m.showAuthor = true;
            
            inboxTab.addItem(new MessageItem(m));
        }
    }

    /** Refresh the unread dots after returning from a chat. */
    public void updateUnreadIndicators() {
        updateUnreadItems(guildsTab);
        updateUnreadItems(dmsTab);
        App.repaint();
    }

    /** Pick up channel caches and DM state refreshed by the background thread. */
    public void refreshFromBackground() {
        updateUnreadIndicators();
    }

    private void updateUnreadItems(ListView list) {
        for (int i = 0; i < list.items.size(); i++) {
            Item item = (Item) list.items.elementAt(i);
            if (!(item instanceof ListItem)) continue;

            ListItem li = (ListItem) item;
            if (li.object instanceof Guild) {
                Guild guild = (Guild) li.object;
                li.unread = UnreadStore.guildHasUnread(guild);
                li.unreadCount = UnreadStore.guildUnreadCount(guild);
                li.mentionCount = UnreadStore.guildMentionCount(guild);
            }
            else if (li.object instanceof DMChannel) {
                DMChannel dm = (DMChannel) li.object;
                // The DM list is refetched in the background; the item still
                // points at the previous object, so copy the fresh ID over.
                DMChannel fresh = findDMChannel(dm.id);
                if (fresh != null) {
                    dm = fresh;
                    li.object = fresh;
                }
                UnreadStore.applyLastMessageID(dm);
                li.unread = UnreadStore.hasUnread(dm);
                li.unreadCount = UnreadStore.getUnreadCount(dm);
                li.mentionCount = li.unread ? li.unreadCount : 0;
            }
            li.needRecalc();
        }
    }

    private DMChannel findDMChannel(String channelID) {
        try {
            Vector dms = acc.getDMChannels(false);
            for (int i = 0; i < dms.size(); i++) {
                DMChannel dm = (DMChannel) dms.elementAt(i);
                if (dm.id.equals(channelID)) return dm;
            }
        }
        catch (DiscordException e) {
            e.printStackTrace();
        }
        return null;
    }

    public void showErrorOnTab(int tabIndex) {
        ListView tab = (ListView) tabs.elementAt(tabIndex);
        tab.removeAllItems();
        tab.addItem(new FailedToLoadItem());
    }

    private void fetchTabData(int action) {
        new HTTPThread(action, this).start();
        // HTTPThread calls populate*Tab or showErrorOnTab
    }

    private boolean currentTabNeedsLoading() {
        return (currentTabIndex == TAB_DMS && dmsTabNeedsLoad) ||
            (currentTabIndex == TAB_INBOX && inboxTabNeedsLoad);
    }

    public void currentTabChanged(int currentTabIndex) {
        if (currentTabNeedsLoading()) {
            refreshCurrentTab();
        }
    }

    public void commandAction(Command c, Displayable d) {
        switch (c.getPriority()) {
            case CMD_QUIT: {
                promptQuit();
                break;
            }
            case CMD_REFRESH: {
                refreshCurrentTab();
                break;
            }
            case CMD_SETTINGS: {
                App.pushScreen(new SettingsScreen());
                break;
            }
            case CMD_LOG_OUT: {
                App.replaceScreen(new AccountListScreen());
                break;
            }
            case CMD_MUTE: {
                muteSelected(false);
                break;
            }
            case CMD_MUTE_MENTIONS: {
                muteSelected(true);
                break;
            }
            case CMD_MARK_READ: {
                markSelectedRead();
                break;
            }
            case CMD_CLEAN_VIDEOS: {
                try {
                    VideoLauncher.cleanupStale();
                }
                catch (Throwable ignored) {}
                Alert alert = new Alert("Discofi", "Vídeos temporales borrados",
                    null, AlertType.INFO);
                AppBase.disp.setCurrent(alert, d);
                break;
            }
            case CMD_QUIT_PROMPT_YES: {
                App.instance.destroyApp(true);
                break;
            }
            case CMD_QUIT_PROMPT_NO: {
                App.popScreen();
                break;
            }
        }
    }

    /** Mark the highlighted server or DM as read. */
    private void markSelectedRead() {
        ListView tab = getCurrentTab();
        if (tab.items.size() == 0) return;

        Item item = (Item) tab.items.elementAt(tab.highlightedIndex);
        if (!(item instanceof ListItem)) return;

        Object target = ((ListItem) item).object;
        if (target instanceof DMChannel) {
            UnreadStore.markChannelRead((DMChannel) target);
            updateUnreadIndicators();
            showMuteStatus("Chat marked as read");
        }
        else if (target instanceof Guild) {
            UnreadStore.markGuildRead((Guild) target);
            updateUnreadIndicators();
            showMuteStatus("Server marked as read");
        }
    }

    /** Toggle mute, or mute except mentions, for the highlighted item. */
    private void muteSelected(boolean exceptMentions) {
        ListView tab = getCurrentTab();
        if (tab.items.size() == 0) return;

        Item item = (Item) tab.items.elementAt(tab.highlightedIndex);
        if (!(item instanceof ListItem)) return;

        Object target = ((ListItem) item).object;
        if (target instanceof DMChannel) {
            DMChannel dm = (DMChannel) target;
            if (exceptMentions) {
                MuteStore.setChannelMode(dm.id, MuteStore.MODE_MENTIONS);
                showMuteStatus("Chat muted except mentions");
            } else {
                MuteStore.toggleChannel(dm.id);
                showMuteStatus(MuteStore.isChannelMuted(dm.id)
                    ? "Chat muted" : "Chat unmuted");
            }
        }
        else if (target instanceof Guild) {
            Guild guild = (Guild) target;
            if (exceptMentions) {
                MuteStore.setGuildMode(guild.id, MuteStore.MODE_MENTIONS);
                showMuteStatus("Server muted except mentions");
            } else {
                MuteStore.toggleGuild(guild.id);
                showMuteStatus(MuteStore.isGuildMuted(guild.id)
                    ? "Server muted" : "Server unmuted");
            }
        }
    }

    /** The main screen has no list banner; a short alert is the feedback. */
    private void showMuteStatus(String message) {
        Alert alert = new Alert("Discofi", message, null, AlertType.INFO);
        alert.setTimeout(1200);
        AppBase.disp.setCurrent(alert, AppCanvas.instance);
    }

    public void itemSelected(Item i) {
        if (currentTabIndex == TAB_GUILDS) {
            ListItem li = (ListItem) i;
            Guild guild = (Guild) li.object;
            App.pushScreen(new ChannelListScreen(guild));
        }
        else if (currentTabIndex == TAB_DMS) {
            ListItem li = (ListItem) i;
            DMChannel dmChannel = (DMChannel) li.object;
            App.pushScreen(new ChatScreen(dmChannel));
        }
    }

    private void promptQuit() {
        Font largerBold = Fonts.get(1, true, false, false);

        String appName = App.instance.getAppProperty("MIDlet-Name");

        Dialog d = new Dialog();
        d.listView.addItem(new StringItem("Quit", largerBold));
        d.listView.addItem("Are you sure you want to quit " + appName + "?");

        d.setCommandListener(this);
        d.addCommand(new Command("Yes", Command.OK, CMD_QUIT_PROMPT_YES));
        d.addCommand(new Command("No", Command.BACK, CMD_QUIT_PROMPT_NO));

        App.pushScreen(d);
    }

    private void refreshCurrentTab() {
        ListView tab = getCurrentTab();
        tab.removeAllItems();
        tab.addItem(new LoadingItem());

        switch (currentTabIndex) {
            case TAB_GUILDS: {
                fetchTabData(HTTPThread.ACTION_FETCH_GUILDS);
                break;
            }
            case TAB_DMS: {
                fetchTabData(HTTPThread.ACTION_FETCH_DM_CHANNELS);
                dmsTabNeedsLoad = false;
                break;
            }
            case TAB_INBOX: {
                fetchTabData(HTTPThread.ACTION_FETCH_INBOX);
                inboxTabNeedsLoad = false;
                break;
            }
        }
    }
}