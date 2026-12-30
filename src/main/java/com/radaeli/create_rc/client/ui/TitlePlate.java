package com.radaeli.create_rc.client.ui;

import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/**
 * The strip on top of every panel: a status socket, the title and, on the right, the state in a word. The socket lights
 * in the state's colour; at rest it stays dark and the word is muted.
 */
public final class TitlePlate extends UiComponent {
    public static final int HEIGHT = 18;
    private static final int PAD = 8;
    private static final int SOCKET = 6;

    /** Where the title starts, for one that is edited in place over it ({@link TitleField}). */
    public static final int TITLE_X = PAD + SOCKET + 5;

    private Component title;
    private Component state = Component.empty();
    /** The colour of a lit socket, or {@link RcTheme#MUTED} at rest. */
    private int color = RcTheme.MUTED;

    public TitlePlate(Component title) {
        this.title = title;
    }

    public TitlePlate setTitle(Component title) {
        this.title = title;
        return this;
    }

    public TitlePlate setState(Component state, int color) {
        this.state = state;
        this.color = color;
        return this;
    }

    @Override
    protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
        int stateWidth = font.width(state);
        return new UiSize(PAD * 2 + SOCKET + 5 + font.width(title) + (stateWidth == 0 ? 0 : 8 + stateWidth), HEIGHT)
                .constrain(maxWidth, maxHeight);
    }

    /** The width left for the title beside the state, once the plate has its bounds. */
    public int titleRoom(Font font) {
        return titleRoom(font, bounds().width());
    }

    /** The width left for the title beside the state in a plate {@code width} wide. */
    public int titleRoom(Font font, int width) {
        int stateWidth = font.width(state);
        return width - PAD * 2 - SOCKET - 5 - (stateWidth == 0 ? 0 : 8 + stateWidth);
    }

    @Override
    public boolean contentFits(Font font, UiTheme theme) {
        return font.width(title) <= titleRoom(font);
    }

    @Override
    public void render(UiContext context) {
        Bounds b = bounds();
        UiPaint.rect(context, b, RcTheme.CARD);
        UiPaint.rect(context, new Bounds(b.x(), b.bottom() - 1, b.width(), 1), RcTheme.EDGE);
        int textY = b.y() + (b.height() - 1 - 8) / 2;
        Bounds socket = new Bounds(b.x() + PAD, b.y() + (b.height() - 1 - SOCKET) / 2, SOCKET, SOCKET);
        UiPaint.rect(context, socket, RcTheme.EDGE_LIGHT);
        UiPaint.rect(context, new Bounds(socket.x() + 1, socket.y() + 1, SOCKET - 2, SOCKET - 2),
                color == RcTheme.MUTED ? RcTheme.WELL : color);
        UiPaint.text(context, UiText.ellipsize(context.font(), title, Math.max(0, titleRoom(context.font()))),
                socket.right() + 5, textY, RcTheme.TEXT, com.radaeli.ruilib.ui.UiTextStyle.BODY);
        UiPaint.text(context, state, b.right() - PAD - context.font().width(state), textY, color);
    }
}
