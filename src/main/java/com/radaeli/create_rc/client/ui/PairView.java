package com.radaeli.create_rc.client.ui;

import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.ruilib.compat.create.RedstoneLinkFrequencySlots;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.ItemRenderer;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.world.item.ItemStack;

/** A signal to look at: its pair, red then blue, like Create's frequency slots. */
public final class PairView extends UiComponent {
    public static final int SLOT = RedstoneLinkFrequencySlots.DEFAULT_SLOT_SIZE;
    private static final int GAP = 2;
    public static final int WIDTH = SLOT * 2 + GAP;

    private final FrequencyPair pair;

    public PairView(FrequencyPair pair) {
        this.pair = pair;
    }

    @Override
    protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
        return new UiSize(WIDTH, SLOT).constrain(maxWidth, maxHeight);
    }

    @Override
    public void render(UiContext context) {
        for (int part = 0; part < 2; part++) {
            Bounds slot = slot(part);
            UiPaint.rect(context, slot, RcTheme.WELL);
            UiPaint.rect(context, new Bounds(slot.x() + 1, slot.y() + 1, slot.width() - 2, slot.height() - 2),
                    (part == 0 ? RedstoneLinkFrequencySlots.DEFAULT_FIRST_COLOR
                            : RedstoneLinkFrequencySlots.DEFAULT_SECOND_COLOR).argb());
            ItemStack stack = pair.part(part);
            if (!stack.isEmpty()) {
                ItemRenderer.render(context, stack, slot.centerX() - 8, slot.centerY() - 8);
            }
        }
    }

    private Bounds slot(int part) {
        return new Bounds(bounds().x() + part * (SLOT + GAP), bounds().y(), SLOT, SLOT);
    }

    @Override
    public ItemStack itemTooltipAt(double mouseX, double mouseY) {
        for (int part = 0; part < 2; part++) {
            if (slot(part).contains(mouseX, mouseY)) {
                return pair.part(part);
            }
        }
        return ItemStack.EMPTY;
    }
}
