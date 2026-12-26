package com.radaeli.create_rc.client.ui;

import com.radaeli.ruilib.ui.AbsoluteLayout;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Divider;
import com.radaeli.ruilib.ui.Insets;
import com.radaeli.ruilib.ui.Label;
import com.radaeli.ruilib.ui.Panel;
import com.radaeli.ruilib.ui.Toggle;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.UiTheme;
import com.radaeli.ruilib.ui.UiComponent;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** The pieces the mod's screens are laid out with: a framed plate, a rule between sections and a row with its value. */
public final class RcPanel {
    /** Height of a row with a control in it, and of a button beside one. */
    public static final int ROW_H = 16;
    private static final int SWITCH_W = 24;

    private RcPanel() {
    }

    /** A framed plate around {@code content}, which keeps the frame's pixel free on every side. */
    public static Panel plate(UiComponent content) {
        return new Panel(content, Insets.all(1));
    }

    public static void rule(AbsoluteLayout body, int x, int y, int width) {
        body.addAt(new Divider(Divider.Orientation.HORIZONTAL, 1, null, Insets.ZERO), new Bounds(x, y, width, 1));
    }

    /** One line, cut with an ellipsis; {@code tooltip} must then say the rest. */
    public static Label line(Component text, int color, Tooltip tooltip) {
        Label label = new Label(text, color).setOverflow(UiText.Overflow.ELLIPSIS, 1);
        if (tooltip != null) {
            label.tooltip(tooltip);
        }
        return label;
    }

    /** A muted label with its value on the right, for what the player reads but cannot change. */
    public static UiComponent value(Component label, Component value, int color, Tooltip tooltip) {
        UiComponent row = new ValueRow(label, value, color);
        if (tooltip != null) {
            row.tooltip(tooltip);
        }
        return row;
    }

    /** Lays a muted label with a switch on the right into {@code place}; both carry the tooltip. */
    public static Toggle toggle(AbsoluteLayout body, Bounds place, Component label, boolean on, Tooltip tooltip,
                                Consumer<Boolean> onChange) {
        int pad = RcTheme.THEME.tokens().buttonPadding().left();
        Toggle toggle = new Toggle(Component.empty(), on, onChange);
        toggle.tooltip(tooltip);
        Label name = line(label, RcTheme.MUTED, tooltip);
        body.addAt(name, new Bounds(place.x(), place.y() + (place.height() - 8) / 2, place.width() - SWITCH_W - pad - 4, 9));
        body.addAt(toggle, new Bounds(place.right() - SWITCH_W - pad, place.y(), SWITCH_W + pad, place.height()));
        return toggle;
    }

    private static final class ValueRow extends UiComponent {
        private final Component label;
        private final Component value;
        private final int color;

        ValueRow(Component label, Component value, int color) {
            this.label = label;
            this.value = value;
            this.color = color;
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return new UiSize(font.width(label) + 6 + font.width(value), ROW_H).constrain(maxWidth, maxHeight);
        }

        @Override
        public boolean contentFits(Font font, UiTheme theme) {
            return font.width(label) + 6 + font.width(value) <= bounds().width();
        }

        @Override
        public void render(UiContext context) {
            Bounds b = bounds();
            int y = b.y() + (b.height() - 8) / 2;
            UiPaint.text(context, label, b.x(), y, RcTheme.MUTED);
            UiPaint.text(context, value, b.right() - context.font().width(value), y, color);
        }
    }
}
