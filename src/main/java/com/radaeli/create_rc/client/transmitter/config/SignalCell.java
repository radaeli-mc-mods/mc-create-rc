package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.transmitter.TransmitterUi;
import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.ruilib.compat.create.RedstoneLinkFrequencySlots;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.DragSource;
import com.radaeli.ruilib.ui.DropTarget;
import com.radaeli.ruilib.ui.ItemRenderer;
import com.radaeli.ruilib.ui.UiContainer;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import net.minecraft.world.item.ItemStack;

/**
 * One slot of the transmitter with the signal it sends and its key. The whole signal can be dragged from anywhere on it,
 * the key box aside, onto another cell: the two trade signals, and an empty one simply takes it. The items of the pair are
 * set one by one from the inventory, as in Create.
 */
abstract class SignalCell extends UiContainer implements DragSource, DropTarget {
    /** What is dragged: the slot whose signal is on the way. */
    record Signal(String from) {
    }

    protected final ConfigEditor editor;
    protected final ControlLayout.Slot slot;
    protected final RedstoneLinkFrequencySlots frequency = new RedstoneLinkFrequencySlots();
    protected final KeyBox key;
    /** True while the server's values are written in, so that they are not sent back. */
    private boolean refreshing;
    private boolean target;

    SignalCell(ConfigEditor editor, ControlLayout.Slot slot) {
        this.editor = editor;
        this.slot = slot;
        this.key = new KeyBox(editor, slot);
        frequency.setOnFrequencyChanged((first, second) -> {
            if (!refreshing) {
                editor.setFrequency(slot, first, second);
            }
        });
        add(frequency);
        add(key);
        refresh();
    }

    void refresh() {
        FrequencyPair pair = editor.pair(slot);
        refreshing = true;
        try {
            frequency.setFrequency(pair.first(), pair.second());
        } finally {
            refreshing = false;
        }
    }

    String ref() {
        return slot.ref();
    }

    protected boolean isSelected() {
        return slot.ref().equals(editor.selected());
    }

    /** Fills the cell: brighter under the pointer, warm when selected, framed in green while a signal would land here. */
    protected void renderBack(UiContext context) {
        Bounds b = bounds();
        boolean hover = b.contains(context.mouseX(), context.mouseY());
        boolean picking = editor.swapping() != null && !slot.ref().equals(editor.swapping());
        UiPaint.rect(context, b, isSelected() ? RcTheme.CARD_SELECTED : hover ? RcTheme.CARD_HOVER : RcTheme.CARD);
        if (target || picking && hover) {
            UiPaint.outline(context, b, RcTheme.GREEN);
        } else if (isSelected()) {
            UiPaint.outline(context, b, RcTheme.COPPER_DARK);
        }
    }

    @Override
    public Object dragPayload(double mouseX, double mouseY) {
        return editor.pair(slot).isEmpty() || key.bounds().contains(mouseX, mouseY) ? null : new Signal(slot.ref());
    }

    @Override
    public void renderDragged(UiContext context, double mouseX, double mouseY) {
        FrequencyPair pair = editor.pair(slot);
        String name = TransmitterUi.slotName(slot).getString();
        int x = (int) mouseX + 6;
        int y = (int) mouseY - 8;
        Bounds box = new Bounds(x, y, 44 + context.font().width(name), 20);
        UiPaint.rect(context, box, RcTheme.CARD);
        UiPaint.outline(context, box, RcTheme.COPPER);
        for (int part = 0; part < 2; part++) {
            ItemStack stack = pair.part(part);
            if (!stack.isEmpty()) {
                ItemRenderer.render(context, stack, x + 2 + part * 18, y + 2);
            }
        }
        UiPaint.text(context, name, x + 40, y + 6, RcTheme.TEXT);
    }

    @Override
    public void dragMoved(Object payload, boolean over, double mouseX, double mouseY) {
        target = over && payload instanceof Signal signal && !signal.from().equals(slot.ref());
    }

    @Override
    public boolean drop(Object payload, double mouseX, double mouseY) {
        if (!(payload instanceof Signal signal)) {
            return false;
        }
        editor.swap(signal.from(), slot.ref());
        return true;
    }
}
