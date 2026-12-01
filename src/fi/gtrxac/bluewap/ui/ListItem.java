package fi.gtrxac.bluewap.ui;

import fi.gtrxac.bluewap.*;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import tube42.lib.imagelib.ImageUtils;

/**
 * Item for selectable lists.
 * 
 * For the correct layout, a BlankItem(0) should be added
 * before every cluster of ListItems.
 */
public class ListItem extends Item {
    public String text;
    private String displayText;
    public Object object;
    public boolean unread;
    /** Messages known to be unread; 0 when no count has been fetched yet. */
    public int unreadCount;
    /** Mentions (and replies) among those messages; drawn in a red circle. */
    public int mentionCount;

    /** Discord's grey, used behind the plain unread count. */
    private static final int UNREAD_BADGE_COLOR = 0x4F545C;
    /** Discord's red, used behind the mention count. */
    private static final int MENTION_BADGE_COLOR = 0xDD2222;

    private static int paddingY;
    private static int imageHash;
    private static Image arrowImage;

    public ListItem(String text) {
        super(true);
        this.text = text;
    }

    /**
     * 'object' can be any application-defined object that this ListItem refers to.
     * It is simply stored by this class for later retrieval e.g. when the item is selected.
     */
    public ListItem(String text, Object object) {
        this(text);
        this.object = object;
    }

    public void draw(Graphics g, ListScreen screen, int width, boolean highlighted) {
        if (highlighted) {
            g.setColor(Colors.listItemBackgroundSel);
            g.fillRect(0, -screen.itemPadding, width, height + 1);

            drawHighlight(g, 0, -screen.itemPadding, width, height + 1);

            g.setColor(Colors.listItemTextSel);
        }
        else {
            g.setColor(Colors.listItemText);
        }

        g.setFont(Fonts.plain);
        g.drawString(displayText, Fonts.height/4, paddingY, 0);

        // Two counters, right to left: mentions in red, then the plain unread
        // count in grey. Every channel and server with unread messages shows
        // the grey one; the red one appears on top of it when some of those
        // messages are mentions or replies. When every unread message is a
        // mention (a DM, or a channel where someone only ever mentioned you)
        // the two would carry the same number, so only the red one is drawn.
        if (unreadCount > 0 || mentionCount > 0) {
            int rightEdge = width - Fonts.height;

            if (mentionCount > 0) {
                int diameter = badgeDiameter(mentionCount);
                rightEdge -= diameter;
                drawBadge(g, rightEdge, diameter, mentionCount, MENTION_BADGE_COLOR);
                rightEdge -= 2;
            }
            if (unreadCount > 0 && unreadCount > mentionCount) {
                int diameter = badgeDiameter(unreadCount);
                rightEdge -= diameter;
                drawBadge(g, rightEdge, diameter, unreadCount, UNREAD_BADGE_COLOR);
            }
        }
        else if (unread) {
            int dotSize = Math.max(5, Fonts.height/4);
            int dotX = width - Fonts.height - dotSize;
            int dotY = paddingY + (Fonts.height - dotSize) / 2;

            g.setColor(0xDD2222);
            g.fillArc(dotX, dotY, dotSize, dotSize, 0, 360);
        }

        if (!highlighted) {
            g.setColor(Colors.spacerItem);
            g.drawLine(0, height - 1, width - 1, height - 1);
        }

        g.drawImage(arrowImage, width - Fonts.height/3, paddingY,
            Graphics.TOP | Graphics.RIGHT);
    }

    public void recalc(int width, ListScreen screen, Item aboveItem) {
        paddingY = Platform.isTouch ? Fonts.height/3 : Fonts.height/6;

        height = Fonts.height + paddingY*2 + screen.itemPadding + 1;

        int textWidth = width - Fonts.height/4 - Fonts.height - Fonts.height/3;
        if (unread) textWidth -= Fonts.height;

        // Reserve the space both badges actually take, so a two or three digit
        // count does not run underneath them.
        if (mentionCount > 0) {
            textWidth -= badgeDiameter(mentionCount) + 2;
        }
        if (unreadCount > 0 && unreadCount > mentionCount) {
            textWidth -= badgeDiameter(unreadCount);
        }

        displayText = Util.stringToWidth(text, Fonts.plain, textWidth);

        int newImageSize = Fonts.height;
        int newImageHash = newImageSize + Colors.listItemArrow;

        if (imageHash != newImageHash) {
            arrowImage = null;
            arrowImage = createArrowImage(newImageSize, Colors.listItemArrow);
            imageHash = newImageHash;
        }
    }

    /**
     * Width of the circle a count needs. Shared by draw and recalc so the text
     * is truncated against the space the badges really occupy.
     */
    private static int badgeDiameter(int value) {
        String text = value > 99 ? "99+" : Integer.toString(value);
        return Math.max(Fonts.height, Fonts.bold.stringWidth(text) + 4);
    }

    /**
     * A filled circle with a white number in it, Discord style: grey for the
     * unread count, red for mentions.
     */
    private void drawBadge(Graphics g, int x, int diameter, int value, int color) {
        String text = value > 99 ? "99+" : Integer.toString(value);
        int textWidth = Fonts.bold.stringWidth(text);
        int y = paddingY + (Fonts.height - diameter) / 2;

        g.setColor(color);
        g.fillArc(x, y, diameter, diameter, 0, 360);

        g.setColor(0xFFFFFF);
        g.setFont(Fonts.bold);
        g.drawString(text, x + (diameter - textWidth) / 2,
                paddingY + (Fonts.height - Fonts.bold.getHeight()) / 2,
                Graphics.TOP | Graphics.LEFT);
    }

    private Image createArrowImage(int size, int color) {
        int renderSize = (size*Platform.vectorRenderScale + 13)/14*14;
        int blockSize = renderSize/14;

        Image result = Image.createImage(renderSize, renderSize);
        Graphics g = result.getGraphics();

        // background
        g.setColor(0xFF0000);
        g.fillRect(0, 0, renderSize, renderSize);

        // outline
        g.setColor(color);
        g.fillArc(blockSize, blockSize, blockSize*12, blockSize*12, 0, 360);

        // fill insides
        g.setColor(0xFF0000);
        g.fillArc(blockSize*2, blockSize*2, blockSize*10, blockSize*10, 0, 360);

        // triangle
        g.setColor(color);
        g.fillTriangle(
            blockSize*6, blockSize*4,
            blockSize*9, blockSize*7,
            blockSize*6, blockSize*10);

        // triangle with background color to make it an arrow
        int thickness = blockSize*3/2;
        g.setColor(0xFF0000);
        g.fillTriangle(
            blockSize*6, blockSize*4 + thickness,
            blockSize*9 - thickness, blockSize*7,
            blockSize*6, blockSize*10 - thickness);
        
        // make transparent
        int[] rgb = new int[renderSize*renderSize];
        result.getRGB(rgb, 0, renderSize, 0, 0, renderSize, renderSize);
        result = null;
        int topLeft = rgb[0];  // color of an unpainted pixel

        for (int i = 0; i < rgb.length; i++) {
            // Make every unpainted (white) pixel transparent (0 alpha).
            // Using the same color as the button's outline to avoid ugly outlines
            if (rgb[i] == topLeft) {
                rgb[i] = color & 0x00FFFFFF;
            }
        }

        result = Image.createRGBImage(rgb, renderSize, renderSize, true);

        return ImageUtils.resize(result, size, size, true, true);
    }
}