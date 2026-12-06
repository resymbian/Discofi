package fi.gtrxac.discord;

import java.util.*;
import cc.nnproject.json.*;
import fi.gtrxac.discord.model.*;
import fi.gtrxac.bluewap.ui.*;
import fi.gtrxac.bluewap.*;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Displayable;

public class ChannelListScreen extends ListScreen implements CommandListener {
    public static final int CMD_BACK = 1;
    public static final int CMD_REFRESH = 2;
    public static final int CMD_MUTE_SERVER = 3;
    public static final int CMD_MUTE_CHANNEL = 4;
    public static final int CMD_MUTE_CHANNEL_MENTIONS = 5;
    public static final int CMD_MARK_READ = 6;
    public static final int CMD_MARK_SERVER_READ = 7;

    private static final Command muteServerCommand =
        new Command("Mute server", Command.SCREEN, CMD_MUTE_SERVER);

    private static final Command unmuteServerCommand =
        new Command("Unmute server", Command.SCREEN, CMD_MUTE_SERVER);

    private Guild guild;
    private final Vector channelIDs = new Vector();

    public ChannelListScreen(Guild guild) {
        super();
        setTitle(guild.getName());

        this.guild = guild;

        setCommandListener(this);
        addCommand(new Command("Back", Command.BACK, CMD_BACK));
        addCommand(new Command("Refresh", Command.SCREEN, CMD_REFRESH));
        addCommand(new Command("Mute/unmute chat", Command.SCREEN,
            CMD_MUTE_CHANNEL));
        addCommand(new Command("Mute except mentions", Command.SCREEN,
            CMD_MUTE_CHANNEL_MENTIONS));
        addCommand(new Command("Mark channel read", Command.SCREEN,
            CMD_MARK_READ));
        addCommand(new Command("Mark server read", Command.SCREEN,
            CMD_MARK_SERVER_READ));
        updateMuteServerCommand();
        
        loadOrFetchData();
    }

    private void loadOrFetchData() {
        Account acc = Accounts.getActive();
        Vector cachedChannels = acc.channelCache.get(guild.id);

        if (cachedChannels != null) {
            populate(cachedChannels);
        }
        // Always ask for the live list: channels created on another device
        // must appear without opening Options > Refresh.
        fetchData();
    }

    private void fetchData() {
        HTTPThread h = new HTTPThread(HTTPThread.ACTION_FETCH_GUILD_CHANNELS, this);
        h.guild = guild;
        h.start();
    }

    public void commandAction(Command c, Displayable d) {
        switch (c.getPriority()) {
            case CMD_BACK: {
                Screen previous = App.getPreviousScreen();
                if (previous instanceof MainScreen) {
                    ((MainScreen) previous).updateUnreadIndicators();
                }
                App.popScreen();
                break;
            }
            case CMD_REFRESH: {
                fetchData();
                break;
            }
            case CMD_MUTE_CHANNEL: {
                if (items.size() == 0) break;
                Item selected = (Item) items.elementAt(highlightedIndex);
                if (!(selected instanceof ListItem)) break;

                Channel channel = (Channel) ((ListItem) selected).object;
                MuteStore.toggleChannel(channel.id);
                setBannerText(MuteStore.isChannelMuted(channel.id)
                    ? "Chat muted" : "Chat unmuted");
                break;
            }
            case CMD_MUTE_CHANNEL_MENTIONS: {
                if (items.size() == 0) break;
                Item selected = (Item) items.elementAt(highlightedIndex);
                if (!(selected instanceof ListItem)) break;

                Channel channel = (Channel) ((ListItem) selected).object;
                MuteStore.setChannelMode(channel.id,
                    MuteStore.MODE_MENTIONS);
                setBannerText("Chat muted except mentions");
                break;
            }
            case CMD_MUTE_SERVER: {
                MuteStore.toggleGuild(guild.id);
                updateMuteServerCommand();
                setBannerText(MuteStore.isGuildMuted(guild.id)
                    ? "Server muted" : "Server unmuted");
                break;
            }
            case CMD_MARK_READ: {
                if (items.size() == 0) break;
                Item selected = (Item) items.elementAt(highlightedIndex);
                if (!(selected instanceof ListItem)) break;

                Channel channel = (Channel) ((ListItem) selected).object;
                UnreadStore.markChannelRead(channel);
                updateUnreadIndicators();
                setBannerText("Channel marked as read");
                break;
            }
            case CMD_MARK_SERVER_READ: {
                UnreadStore.markGuildRead(guild);
                updateUnreadIndicators();
                setBannerText("Server marked as read");
                break;
            }
        }
    }

    private void updateMuteServerCommand() {
        removeCommand(muteServerCommand);
        removeCommand(unmuteServerCommand);
        addCommand(MuteStore.isGuildMuted(guild.id)
            ? unmuteServerCommand : muteServerCommand);
    }

    public void itemSelected(Item i) {
        if (i instanceof ListItem) {
            ListItem li = (ListItem) i;
            Channel channel = (Channel) li.object;
            ChatScreen chat = new ChatScreen(channel);
            chat.setGuildID(guild.id);
            App.pushScreen(chat);
        }
    }

    public void populate(Vector categories) {
        removeAllItems();
        channelIDs.setSize(0);

        for (int i = 0; i < categories.size(); i++) {
            ChannelCategory category = (ChannelCategory) categories.elementAt(i);

            if (category.name != null) {
                addItem(new ChannelCategoryItem(category.name));
                addItem(new BlankItem(0));
            }
            
            for (int j = 0; j < category.children.size(); j++) {
                Channel channel = (Channel) category.children.elementAt(j);
                UnreadStore.applyLastMessageID(channel);

                channelIDs.addElement(channel.id);
                ListItem item = new ListItem(channel.name, channel);
                item.unread = UnreadStore.hasUnread(channel);
                item.unreadCount = UnreadStore.getUnreadCount(channel);
                item.mentionCount = UnreadStore.getMentionCount(channel);
                if (item.unread) UnreadCounter.request(channel, guild.id);
                addItem(item);
            }
        }
    }

    /**
     * Apply a channel list fetched by the background refresher. Repopulating
     * only when the IDs changed keeps the selection and scroll position stable
     * while the unread numbers update in place.
     */
    public void refreshFromBackground() {
        Account acc = Accounts.getActive();
        if (acc == null) return;

        Vector categories = acc.channelCache.get(guild.id);
        if (categories == null) return;

        Vector freshIDs = new Vector();
        for (int i = 0; i < categories.size(); i++) {
            ChannelCategory category = (ChannelCategory) categories.elementAt(i);
            for (int j = 0; j < category.children.size(); j++) {
                freshIDs.addElement(((Channel) category.children.elementAt(j)).id);
            }
        }

        if (freshIDs.equals(channelIDs)) {
            updateUnreadIndicators();
            return;
        }

        String selectedID = null;
        if (highlightedIndex >= 0 && highlightedIndex < items.size()) {
            Item item = (Item) items.elementAt(highlightedIndex);
            if (item instanceof ListItem && ((ListItem) item).object instanceof Channel) {
                selectedID = ((Channel) ((ListItem) item).object).id;
            }
        }
        int previousScroll = scroll;

        populate(categories);

        if (selectedID != null) {
            for (int i = 0; i < items.size(); i++) {
                Item item = (Item) items.elementAt(i);
                if (item instanceof ListItem && ((ListItem) item).object instanceof Channel
                        && selectedID.equals(((Channel) ((ListItem) item).object).id)) {
                    highlightedIndex = i;
                    break;
                }
            }
        }
        scroll = previousScroll;
        needRecalc();
        App.repaint();
    }

    /** Refresh unread dots after returning from a chat. */
    public void updateUnreadIndicators() {
        for (int i = 0; i < items.size(); i++) {
            Item item = (Item) items.elementAt(i);
            if (!(item instanceof ListItem)) continue;

            ListItem li = (ListItem) item;
            if (li.object instanceof Channel) {
                Channel channel = (Channel) li.object;
                li.unread = UnreadStore.hasUnread(channel);
                li.unreadCount = UnreadStore.getUnreadCount(channel);
                li.mentionCount = UnreadStore.getMentionCount(channel);
                if (li.unread) UnreadCounter.request(channel, guild.id);
                li.needRecalc();
            }
        }
        App.repaint();
    }

    public void showError() {
        removeAllItems();
        addItem(new FailedToLoadItem());
    }
}