package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.transmitter.TransmitterUi;
import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

/** One direction of a stick, where the stick has it: the pair beside its key, or above it at the sides. */
final class DirectionCell extends SignalCell {
    static final int WIDE_W = 88;
    static final int WIDE_H = 20;
    static final int TALL_W = 48;
    static final int TALL_H = 37;
    private static final int PAIR_W = 38;

    private final boolean tall;

    DirectionCell(ConfigEditor editor, ControlLayout.Slot slot, boolean tall) {
        super(editor, slot);
        this.tall = tall;
    }

    @Override
    protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
        return new UiSize(tall ? TALL_W : WIDE_W, tall ? TALL_H : WIDE_H).constrain(maxWidth, maxHeight);
    }

    @Override
    protected void layoutChildren(Font font, UiTheme theme) {
        Bounds b = bounds();
        if (tall) {
            frequency.layout(font, theme, new Bounds(b.x() + (b.width() - PAIR_W) / 2, b.y() + 1, PAIR_W, 18));
            key.layout(font, theme, new Bounds(b.x() + 1, b.y() + 20, b.width() - 2, KeyBox.HEIGHT));
        } else {
            frequency.layout(font, theme, new Bounds(b.x() + 1, b.y() + 1, PAIR_W, 18));
            key.layout(font, theme, new Bounds(b.right() - 1 - KeyBox.WIDTH, b.y() + 2, KeyBox.WIDTH, KeyBox.HEIGHT));
        }
    }

    @Override
    public void render(UiContext context) {
        renderBack(context);
        super.render(context);
        if (editor.isFresh(slot)) {
            UiPaint.rect(context, new Bounds(bounds().x(), bounds().y(), 3, 3), RcTheme.GREEN);
        }
    }

    @Override
    public Tooltip tooltipAt(double mouseX, double mouseY) {
        Component name = TransmitterUi.slotName(slot);
        if (editor.pair(slot).isEmpty()) {
            return Tooltip.of(name);
        }
        Component drag = Component.translatable("gui.create_rc.transmitter.drag").withColor(RcTheme.MUTED);
        return editor.isFresh(slot)
                ? Tooltip.of(name, Component.translatable("gui.create_rc.transmitter.fresh").withColor(RcTheme.GREEN), drag)
                : Tooltip.of(name, drag);
    }
}
