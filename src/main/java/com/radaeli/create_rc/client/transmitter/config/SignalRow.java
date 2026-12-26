package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.transmitter.TransmitterUi;
import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.ruilib.compat.create.RedstoneLinkFrequencySlots;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.UiTextStyle;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** A slot as a line of a list: a grip to drag its signal by, its name, its key and its pair. */
final class SignalRow extends SignalCell {
    static final int HEIGHT = 20;
    private static final int GRIP_W = 11;
    private static final int PAIR_W = RedstoneLinkFrequencySlots.DEFAULT_SLOT_SIZE * 2 + RedstoneLinkFrequencySlots.DEFAULT_GAP;

    SignalRow(ConfigEditor editor, ControlLayout.Slot slot) {
        super(editor, slot);
    }

    @Override
    protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
        return new UiSize(maxWidth, HEIGHT).constrain(maxWidth, maxHeight);
    }

    @Override
    protected void layoutChildren(Font font, UiTheme theme) {
        Bounds b = bounds();
        frequency.layout(font, theme, new Bounds(b.right() - 1 - PAIR_W, b.y() + 1, PAIR_W, HEIGHT - 2));
        key.layout(font, theme, new Bounds(b.right() - 1 - PAIR_W - 3 - KeyBox.WIDTH, b.y() + 2, KeyBox.WIDTH, KeyBox.HEIGHT));
    }

    private int nameRoom() {
        return key.bounds().x() - bounds().x() - GRIP_W - 3;
    }

    @Override
    public void render(UiContext context) {
        renderBack(context);
        Bounds b = bounds();
        boolean fresh = editor.isFresh(slot);
        boolean full = !editor.pair(slot).isEmpty();
        for (int i = 0; full && i < 6; i++) {
            UiPaint.rect(context, new Bounds(b.x() + 3 + i % 2 * 3, b.y() + 6 + i / 2 * 3, 2, 2),
                    fresh ? RcTheme.GREEN : RcTheme.EDGE_LIGHT);
        }
        int x = b.x() + GRIP_W;
        int color = editor.isHeld(slot) ? RcTheme.GREEN : RcTheme.TEXT;
        List<FormattedCharSequence> lines = context.font().split(TransmitterUi.slotName(slot), Math.max(8, nameRoom()));
        boolean two = fresh || lines.size() > 1;
        UiPaint.text(context, lines.get(0), x, b.y() + (two ? 2 : 6), color, UiTextStyle.BODY);
        if (fresh) {
            UiPaint.text(context, Component.translatable("gui.create_rc.transmitter.fresh"), x, b.y() + 11, RcTheme.GREEN);
        } else if (two) {
            UiPaint.text(context, lines.get(1), x, b.y() + 11, color, UiTextStyle.BODY);
        }
        super.render(context);
    }

    @Override
    public Tooltip tooltipAt(double mouseX, double mouseY) {
        Component name = TransmitterUi.slotName(slot);
        return editor.pair(slot).isEmpty() ? Tooltip.of(name)
                : Tooltip.of(name, Component.translatable("gui.create_rc.transmitter.drag").withColor(RcTheme.MUTED));
    }

    @Override
    public boolean contentFits(Font font, UiTheme theme) {
        return UiText.width(font, TransmitterUi.slotName(slot), theme) <= nameRoom() * 2;
    }
}
