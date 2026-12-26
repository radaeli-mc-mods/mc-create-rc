package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.transmitter.TransmitterUi;
import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.config.ImportSources;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.ItemRenderer;
import com.radaeli.ruilib.ui.Label;
import com.radaeli.ruilib.ui.Modal;
import com.radaeli.ruilib.ui.ScrollView;
import com.radaeli.ruilib.ui.SurfaceVariant;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.apache.commons.lang3.math.NumberUtils;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.function.IntConsumer;

/** The dialogs of "Copy from": the controllers the player carries that can be copied, and what did not fit after it. */
final class CopyDialog {
    private static final int WIDTH = 220;
    private static final int HEIGHT = 130;

    private CopyDialog() {
    }

    static Modal pick(Inventory inventory, TransmitterTier tier, IntConsumer onPick) {
        ScrollView list = new ScrollView(1).setSurface(SurfaceVariant.PLAIN);
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (ImportSources.isImportable(stack, tier)) {
                int picked = slot;
                list.add(new Choice(stack, () -> onPick.accept(picked)));
            }
        }
        if (list.children().isEmpty()) {
            list.add(text(Component.translatable("gui.create_rc.transmitter.copy.none"), RcTheme.MUTED));
        }
        return new Modal(Component.translatable("gui.create_rc.transmitter.copy.title"), list, WIDTH, HEIGHT);
    }

    static Modal leftOut(List<ConfigPayloads.LeftOut> leftOut) {
        ScrollView list = new ScrollView(3).setSurface(SurfaceVariant.PLAIN);
        list.add(text(Component.translatable("gui.create_rc.transmitter.copy.left_out.hint"), RcTheme.MUTED));
        for (ConfigPayloads.LeftOut out : leftOut) {
            MutableComponent line = source(out);
            line.append(line.getString().isEmpty() ? "" : ": ").append(TransmitterUi.pairName(out.pair()));
            list.add(text(line, RcTheme.TEXT));
        }
        return new Modal(Component.translatable("gui.create_rc.transmitter.copy.left_out", leftOut.size()), list, WIDTH, HEIGHT);
    }

    /** What the player knows the command by in the controller it was in; empty when only its signal tells it. */
    private static MutableComponent source(ConfigPayloads.LeftOut out) {
        if (!out.key().isNone()) {
            return TransmitterUi.keyName(out.key()).copy();
        }
        int dot = out.source().lastIndexOf('.');
        int index = dot < 0 ? -1 : NumberUtils.toInt(out.source().substring(dot + 1), -1);
        if (index < 0) {
            return Component.empty();
        }
        if (out.source().startsWith("linked.")) {
            Options options = Minecraft.getInstance().options;
            List<KeyMapping> keys = List.of(options.keyUp, options.keyDown, options.keyLeft, options.keyRight,
                    options.keyJump, options.keyShift);
            return index < keys.size() ? keys.get(index).getTranslatedKeyMessage().copy() : Component.empty();
        }
        return Component.translatable(out.source().startsWith("tweaked.axis.") ? "gui.create_rc.transmitter.copy.source.axis"
                : "gui.create_rc.transmitter.copy.source.button", index + 1);
    }

    private static Label text(Component text, int color) {
        return new Label(text, color).setOverflow(UiText.Overflow.WRAP, 4);
    }

    /** A carried controller; a click copies it. */
    private static final class Choice extends UiComponent {
        private final ItemStack stack;
        private final Runnable onPick;

        Choice(ItemStack stack, Runnable onPick) {
            this.stack = stack;
            this.onPick = onPick;
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return new UiSize(maxWidth, 20).constrain(maxWidth, maxHeight);
        }

        @Override
        public void render(UiContext context) {
            Bounds b = bounds();
            boolean lit = isFocused() || b.contains(context.mouseX(), context.mouseY());
            UiPaint.rect(context, b, lit ? RcTheme.CARD_HOVER : RcTheme.CARD);
            ItemRenderer.render(context, stack, b.x() + 2, b.y() + 2);
            UiPaint.text(context, UiText.ellipsize(context.font(), stack.getHoverName(), b.width() - 26), b.x() + 22, b.y() + 6,
                    RcTheme.TEXT, com.radaeli.ruilib.ui.UiTextStyle.BODY);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                return false;
            }
            ConfigEditor.click();
            onPick.run();
            return true;
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (keyCode != GLFW.GLFW_KEY_ENTER && keyCode != GLFW.GLFW_KEY_SPACE) {
                return false;
            }
            onPick.run();
            return true;
        }

        @Override
        public boolean isFocusable() {
            return true;
        }
    }
}
