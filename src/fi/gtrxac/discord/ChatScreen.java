package fi.gtrxac.discord;

import cc.nnproject.json.*;
import fi.gtrxac.discord.model.*;
import fi.gtrxac.bluewap.ui.*;
import fi.gtrxac.bluewap.*;
import java.util.*;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.TextBox;

public class ChatScreen extends ListScreen implements CommandListener {
    public static final int CMD_BACK = 1;
    public static final int CMD_SEND = 2;
    public static final int CMD_REPLY = 3;
    public static final int CMD_EDIT = 4;
    public static final int CMD_DELETE = 5;
    public static final int CMD_REACT = 6;
    public static final int CMD_REACTIONS = 7;
    public static final int CMD_EMOJI = 8;
    public static final int CMD_REFRESH = 99;
    public static final int CMD_DELETE_PROMPT_YES = 100;
    public static final int CMD_DELETE_PROMPT_NO = 101;
    public static final int CMD_MUTE = 102;
    public static final int CMD_MUTE_MENTIONS = 103;

    public static final int PAGE_INDETERMINATE = -1;

    public Channel channel;
    /** Guild that owns this channel, when it is not a DM. */
    public String guildID;
    private Vector messages;
    public int page;
    public boolean hasLoaded;

    // True while an HTTPThread is fetching this screen. Guards the automatic
    // refresh so two requests cannot overlap.
    public boolean fetching;

    public String messageDraft = "";
    public String editDraft = "";
    public Message editDraftTarget;

    private long unreadMarkerID;

    private static final Command sendCommand = 
        new Command("Send", "Send message", Command.SCREEN, CMD_SEND);

    private static final Command replyCommand =
        new Command("Reply", Command.ITEM, CMD_REPLY);

    private static final Command editCommand =
        new Command("Edit", Command.ITEM, CMD_EDIT);

    private static final Command deleteCommand =
        new Command("Delete", Command.ITEM, CMD_DELETE);    private static final Command refreshCommand = 
        new Command("Refresh", Command.SCREEN, CMD_REFRESH);

    private static final Command muteCommand =
        new Command("Mute chat", Command.SCREEN, CMD_MUTE);

    private static final Command unmuteCommand =
        new Command("Unmute chat", Command.SCREEN, CMD_MUTE);

    private static final Command muteMentionsCommand =
        new Command("Mute except mentions", Command.SCREEN, CMD_MUTE_MENTIONS);

    private static final Command reactCommand =
        new Command("React", Command.ITEM, CMD_REACT);

    private static final Command reactionsCommand =
        new Command("Reactions", Command.ITEM, CMD_REACTIONS);

    private static final Command emojiCommand =
        new Command("Emoji", Command.SCREEN, CMD_EMOJI);

    private static SmallButtonItem olderMessagesButton =
        new SmallButtonItem("Older messages");

    private static SmallButtonItem newerMessagesButton =
        new SmallButtonItem("Newer messages");

    public ChatScreen(Channel channel) {
        // By default, fetch latest messages
        this(channel, null, null, 0);
    }

    public ChatScreen(Channel channel, String paginationType, String paginationMessage, int newPage) {
        super(0, Fonts.height/4);
        setTitle(channel.name);

        this.channel = channel;

        setCommandListener(this);
        addCommand(new Command("Back", Command.BACK, CMD_BACK));
        addCommand(emojiCommand);
        updateMuteCommand();

        fetchMessages(paginationType, paginationMessage, newPage, true);
    }

    /** Called by the channel list, which knows the guild this channel belongs to. */
    public void setGuildID(String guildID) {
        this.guildID = guildID;
        updateMuteCommand();
    }

    private void updateMuteCommand() {
        removeCommand(muteCommand);
        removeCommand(unmuteCommand);
        removeCommand(muteMentionsCommand);

        int mode = MuteStore.channelMode(channel.id);
        if (mode == MuteStore.MODE_ALL) {
            addCommand(unmuteCommand);
            addCommand(muteMentionsCommand);
        } else if (mode == MuteStore.MODE_MENTIONS) {
            addCommand(muteCommand);
            addCommand(unmuteCommand);
        } else {
            addCommand(muteCommand);
            addCommand(muteMentionsCommand);
        }
    }

    public void fetchMessages(String paginationType, String paginationMessage, int newPage, boolean showLoadingAnimation) {
        fetching = true;
        removeCommand(sendCommand);
        removeCommand(replyCommand);
        removeCommand(refreshCommand);

        if (showLoadingAnimation) {
            removeAllItems();
            addItem(new LoadingItem());
        }
        else {
            setBannerText("Loading messages");
        }

        HTTPThread h = new HTTPThread(HTTPThread.ACTION_FETCH_MESSAGES, this);
        h.channel = channel;
        h.paginationType = paginationType;
        h.paginationMessage = paginationMessage;
        h.newPage = newPage;
        h.start();

        IconManager.iconCache.save();
    }

    /**
     * Show/hide commands according to which ones are relevant
     * for the currently highlighted item
     */
    protected void highlightedItemChanged() {
        Item highlighted = getHighlightedItem();

        // Don't allow message actions on status messages
        boolean messageHighlighted = (highlighted instanceof MessageItem) &&
            !((MessageItem) highlighted).message.isStatus;

        boolean ownMessageHighlighted =
            messageHighlighted && ((MessageItem) highlighted).message.isOwn();

        if (messageHighlighted) {
            addCommand(replyCommand);
            addCommand(reactCommand);
        }
        else {
            removeCommand(replyCommand);
            removeCommand(reactCommand);
        }

        boolean hasReactions = messageHighlighted &&
            ((MessageItem) highlighted).message.reactions != null &&
            ((MessageItem) highlighted).message.reactions.size() > 0;

        if (hasReactions) addCommand(reactionsCommand);
        else removeCommand(reactionsCommand);

        if (ownMessageHighlighted) {
            addCommand(editCommand);
            addCommand(deleteCommand);
        }
        else {
            removeCommand(editCommand);
            removeCommand(deleteCommand);
        }
    }

    public void commandAction(Command c, Displayable d) {
        switch (c.getPriority()) {
            case CMD_BACK: {
                IconManager.iconCache.save();
                UnreadStore.saveIfDirty();
                updatePreviousScreenUnread();
                App.popScreen();
                break;
            }
            case CMD_SEND: {
                sendTypingIndicator();
                App.disp.setCurrent(new MessageBox(this, messageDraft));
                break;
            }
            case CMD_REPLY: {
                sendTypingIndicator();
                MessageItem item = (MessageItem) getHighlightedItem();
                App.pushScreen(new ReplyScreen(channel, item.message, messageDraft));
                break;
            }
            case CMD_EDIT: {
                MessageItem item = (MessageItem) getHighlightedItem();
                App.disp.setCurrent(new MessageEditBox(this, item.message));
                break;
            }
            case CMD_DELETE: {
                showDeletePrompt();
                break;
            }
            case CMD_REACT: {
                showReactionPicker();
                break;
            }
            case CMD_REACTIONS: {
                MessageItem item = (MessageItem) getHighlightedItem();
                App.pushScreen(new ReactionsScreen(this, item.message));
                break;
            }
            case CMD_EMOJI: {
                showComposeEmojiPicker();
                break;
            }
            case CMD_REFRESH: {
                fetchMessages(null, null, 0, false);
                break;
            }
            case CMD_MUTE: {
                MuteStore.toggleChannel(channel.id);
                updateMuteCommand();
                setBannerText(MuteStore.isMuted(channel.id, guildID)
                    ? "Chat muted" : "Chat unmuted");
                break;
            }
            case CMD_MUTE_MENTIONS: {
                MuteStore.setChannelMode(channel.id, MuteStore.MODE_MENTIONS);
                updateMuteCommand();
                setBannerText("Chat muted except mentions");
                break;
            }
            case CMD_DELETE_PROMPT_YES: {
                MessageItem item = (MessageItem) getHighlightedItem();

                HTTPThread h = new HTTPThread(HTTPThread.ACTION_DELETE_MESSAGE, this);
                h.editOrDeleteMessage = item.message;
                h.channel = channel;
                h.start();

                App.popScreen();
                break;
            }
            case CMD_DELETE_PROMPT_NO: {
                App.popScreen();
                break;
            }
        }
    }

    public static volatile long lastSentTypingTime;

    private void sendTypingIndicator() {
        if (!Settings.sendTypingIndicator) return;

        // to avoid API spam, only allow sending typing indicator once every 10 sec
        long now = System.currentTimeMillis();
        if (now < lastSentTypingTime + 10000) return;

        HTTPThread h = new HTTPThread(HTTPThread.ACTION_SEND_TYPING);
        h.channel = channel;
        h.start();

        // lastSentTypingTime is updated by thread
    }

    private void showDeletePrompt() {
        Font largerBold = Fonts.get(1, true, false, false);

        MessageItem item = (MessageItem) getHighlightedItem();
        String messagePreview = Util.stringToLength(item.message.content, 80);

        Dialog d = new Dialog();

        d.listView.addItem(new StringItem("Delete this message?", largerBold));
        d.listView.addItem("\"" + messagePreview + "\"");

        d.addCommand(new Command("Yes", Command.OK, CMD_DELETE_PROMPT_YES));
        d.addCommand(new Command("No", Command.BACK, CMD_DELETE_PROMPT_NO));
        d.setCommandListener(this);

        App.pushScreen(d);
    }

    public void itemSelected(Item i) {
        if (i == olderMessagesButton) {
            Message first = (Message) messages.elementAt(0);
            int newPage = (page == PAGE_INDETERMINATE) ? PAGE_INDETERMINATE : (page + 1);

            fetchMessages("before", first.id, newPage, false);
        }
        else if (i == newerMessagesButton) {
            Message last = (Message) messages.lastElement();
            int newPage = (page == PAGE_INDETERMINATE) ? PAGE_INDETERMINATE : (page - 1);

            fetchMessages("after", last.id, newPage, false);
        }
    }

    /**
     * Re-fetch the newest messages while the chat is open. This is what makes
     * Discofi feel live without a gateway: the list no longer stays frozen
     * until the user opens Options and picks Refresh.
     */
    public void autoRefresh() {
        if (!hasLoaded || page != 0 || fetching) return;

        fetching = true;

        HTTPThread h = new HTTPThread(HTTPThread.ACTION_FETCH_MESSAGES, this);
        h.channel = channel;
        h.paginationType = null;
        h.paginationMessage = null;
        h.newPage = 0;
        h.autoRefresh = true;
        h.start();
    }

    /**
     * Merge a freshly fetched newest page into the list without throwing away
     * the messages the user is reading. Only IDs newer than the last known
     * message are appended; edits and reactions still need a manual refresh.
     */
    public void mergeLatest(JSONArray messagesJson) {
        fetching = false;

        if (messages == null || messages.size() == 0) {
            populate(messagesJson, null);
            return;
        }

        Message last = (Message) messages.lastElement();
        long lastID = Long.parseLong(last.id);
        Vector fresh = new Vector();

        // The API returns newest first; walk backwards to append in order.
        for (int i = messagesJson.size() - 1; i >= 0; i--) {
            Message message = new Message(messagesJson.getObject(i));

            try {
                if (Long.parseLong(message.id) > lastID) {
                    fresh.addElement(message);
                }
            }
            catch (Exception e) {}
        }

        if (fresh.size() == 0) return;

        int previousHighlight = getHighlightedIndex();
        boolean atBottom = previousHighlight >= items.size() - 1;

        for (int i = 0; i < fresh.size(); i++) {
            messages.addElement(fresh.elementAt(i));
        }

        Message newest = (Message) messages.lastElement();
        channel.lastMessageID = Long.parseLong(newest.id);
        UnreadStore.setLastMessageID(channel, channel.lastMessageID);
        UnreadStore.markRead(channel, channel.lastMessageID);

        readdItems();

        if (atBottom) {
            setHighlightedIndex(items.size() - 1);
        }
        else {
            setHighlightedIndex(Math.min(previousHighlight, items.size() - 1));
        }

        AppBase.repaint();
    }

    public void populate(JSONArray messagesJson, String paginationType) {
        fetching = false;
        addCommand(sendCommand);
        addCommand(refreshCommand);

        boolean firstLoad = !hasLoaded;
        addMessages(messagesJson, paginationType);

        if (firstLoad && paginationType == null && messages.size() > 0) {
            long lastRead = UnreadStore.getLastRead(channel.id);
            unreadMarkerID = findFirstAfter(lastRead);
        }
        else {
            unreadMarkerID = 0;
        }

        readdItems();

        if (firstLoad && paginationType == null && messages.size() > 0) {
            Message newest = (Message) messages.lastElement();
            channel.lastMessageID = Long.parseLong(newest.id);
            UnreadStore.setLastMessageID(channel, channel.lastMessageID);
            UnreadStore.markRead(channel, channel.lastMessageID);
            unreadMarkerID = 0;
        }

        hasLoaded = true;
    }

    private long findFirstAfter(long messageID) {
        for (int i = 0; i < messages.size(); i++) {
            Message m = (Message) messages.elementAt(i);
            if (Long.parseLong(m.id) > messageID) return Long.parseLong(m.id);
        }
        return 0;
    }

    private void updatePreviousScreenUnread() {
        Screen previous = App.getPreviousScreen();

        if (previous instanceof ChannelListScreen) {
            ((ChannelListScreen) previous).updateUnreadIndicators();
        }
        else if (previous instanceof MainScreen) {
            ((MainScreen) previous).updateUnreadIndicators();
        }
    }

    private void addMessages(JSONArray messagesJson, String paginationType) {
        Vector oldMessages = messages;

        messages = new Vector(messagesJson.size());

        // Loaded a non-full page of messages when selecting "Newer messages" -> keep some of the old ones
        if (page == PAGE_INDETERMINATE && "after".equals(paginationType) &&
            messagesJson.size() < Settings.messageLoadCount) {

            for (int i = messagesJson.size(); i < oldMessages.size(); i++) {
                Object oldMessage = oldMessages.elementAt(i);
                messages.addElement(oldMessage);
            }
            
            // Also, that means we are at the newest messages
            page = 0;
        }

        oldMessages = null;

        for (int i = messagesJson.size() - 1; i >= 0; i--) {
            JSONObject messageJson = messagesJson.getObject(i);
            Message message = new Message(messageJson);

            messages.addElement(message);
        }
    }

    public void readdItems() {
        Vector newItems = new Vector();

        if (messages.size() >= Settings.messageLoadCount || page == PAGE_INDETERMINATE) {
            newItems.addElement(olderMessagesButton);
        }

        addMessageItems(newItems);

        if (page > 0 || page == PAGE_INDETERMINATE) {
            newItems.addElement(newerMessagesButton);
        }
        else if (newItems.size() > 0) {
            newItems.addElement(new BlankItem(-itemPadding));
        }

        calculateMessageGrouping();

        removeAllItems();
        addItems(newItems);
    }

    private void addMessageItems(Vector newItemsOutput) {
        for (int i = 0; i < messages.size(); i++) {
            Message message = (Message) messages.elementAt(i);

            if (unreadMarkerID != 0 && Long.parseLong(message.id) >= unreadMarkerID) {
                newItemsOutput.addElement(new UnreadItem());
                unreadMarkerID = 0;
            }

            newItemsOutput.addElement(new MessageItem(message));

            if (message.attachments != null) {
                for (int j = 0; j < message.attachments.size(); j++) {
                    Attachment att = (Attachment) message.attachments.elementAt(j);

                    newItemsOutput.addElement(new AttachmentItem(att));
                }
            }
        }
    }

    private void calculateMessageGrouping() {
        if (messages.size() == 0) return;

        Message first = (Message) messages.elementAt(0);
        Message above = first;
        String clusterStartID = first.id;
        first.showAuthor = true;

        if (messages.size() == 1) return;

        for (int i = 1; i < messages.size(); i++) {
            Message msg = (Message) messages.elementAt(i);

            // Recalculate "should show author" value for message
            msg.showAuthor = msg.shouldShowAuthor(above, clusterStartID);

            if (msg.showAuthor) clusterStartID = msg.id;
            above = msg;
        }
    }

    private void showReactionPicker() {
        MessageItem item = (MessageItem) getHighlightedItem();
        final Message target = item.message;

        App.pushScreen(new EmojiPickerScreen(new EmojiPickerListener() {
            public void onEmojiPicked(String unicode) {
                sendReaction(target, new Reaction(null, unicode, 0, false));
            }
        }));
    }

    private void showComposeEmojiPicker() {
        App.pushScreen(new EmojiPickerScreen(new EmojiPickerListener() {
            public void onEmojiPicked(String unicode) {
                messageDraft += unicode;
                App.disp.setCurrent(new MessageBox(ChatScreen.this, messageDraft));
            }
        }));
    }

    /** Toggle a reaction locally and send the matching API request. */
    public void toggleReaction(Message message, Reaction reaction) {
        boolean remove = reaction.me;

        HTTPThread h = new HTTPThread(
            remove ? HTTPThread.ACTION_DELETE_REACTION : HTTPThread.ACTION_SEND_REACTION, this);
        h.channel = channel;
        h.reactionMessage = message;
        h.reaction = reaction;
        h.start();

        message.toggleReaction(reaction.id, reaction.name);

        int previous = getHighlightedIndex();
        readdItems();
        setHighlightedIndex(previous);
    }

    private void sendReaction(Message message, Reaction reaction) {
        toggleReaction(message, reaction);
    }

    /**
     * Return true on success, i.e. if the message is on the current page
     */
    public boolean jumpToMessage(String messageID) {
        // Recalc to make sure correct item heights are used to calculate scroll
        recalcNow();

        for (int i = 0; i < items.size(); i++) {
            Item item = (Item) items.elementAt(i);

            if (!(item instanceof MessageItem)) continue;
            if (!((MessageItem) item).message.id.equals(messageID)) continue;

            setHighlightedItem(item);
            return true;
        }

        return false;
    }
}