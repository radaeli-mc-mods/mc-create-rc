package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.transmitter.TransmitterUi;
import com.radaeli.create_rc.client.ui.PairView;
import com.radaeli.create_rc.client.ui.RcPanel;
import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Label;
import com.radaeli.ruilib.ui.Modal;
import com.radaeli.ruilib.ui.ScrollView;
import com.radaeli.ruilib.ui.SurfaceVariant;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiContainer;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.UiTextStyle;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import org.lwjgl.glfw.GLFW;

import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** The list "Pick signal" opens: the labelled signals by label, then the ones nobody labelled. */
final class SignalDialog {
    private static final int WIDTH = 230;
    private static final int HEIGHT = 190;

    private SignalDialog() {
    }

    /** @param current what the control sends now, marked in the list */
    static Modal pick(List<ConfigPayloads.SignalEntry> signals, FrequencyPair current, Consumer<FrequencyPair> onPick) {
        ScrollView list = new ScrollView(1).setSurface(SurfaceVariant.PLAIN);
        if (signals.isEmpty()) {
            list.add(new Label(Component.translatable("gui.create_rc.transmitter.pick.none"), RcTheme.MUTED)
                    .setOverflow(UiText.Overflow.WRAP, 6));
        }
        section(list, "labelled", signals.stream().filter(signal -> !signal.label().isEmpty()).toList(), current, onPick);
        section(list, "unlabelled", signals.stream().filter(signal -> signal.label().isEmpty())
                .sorted(Comparator.comparing((ConfigPayloads.SignalEntry signal) -> !signal.aboard())
                        .thenComparing(signal -> name(signal).getString(),
                                String.CASE_INSENSITIVE_ORDER)).toList(), current, onPick);
        return new Modal(Component.translatable("gui.create_rc.transmitter.pick.title"), list, WIDTH, HEIGHT);
    }

    /** The label, or where a signal nobody labelled is: the blocks its links are placed on. */
    private static Component name(ConfigPayloads.SignalEntry signal) {
        if (!signal.label().isEmpty()) {
            return Component.literal(signal.label());
        }
        return signal.blocks().isEmpty() ? TransmitterUi.pairName(signal.pair())
                : Component.translatable("gui.create_rc.transmitter.pick.on", ComponentUtils.formatList(signal.blocks(),
                        Component.literal(", "), Component::translatable));
    }

    private static void section(ScrollView list, String key, List<ConfigPayloads.SignalEntry> signals, FrequencyPair current,
                                Consumer<FrequencyPair> onPick) {
        if (signals.isEmpty()) {
            return;
        }
        list.add(RcPanel.line(Component.translatable("gui.create_rc.transmitter.pick." + key), RcTheme.MUTED, null));
        signals.forEach(signal -> list.add(new Choice(signal, signal.pair().equals(current), () -> onPick.accept(signal.pair()))));
    }

    /** A signal; a click puts it on the control. */
    private static final class Choice extends UiContainer {
        private static final int HEIGHT = 22;
        private final Component name;
        private final Component where;
        private final PairView pair;
        private final Component items;
        private final boolean current;
        private final Runnable onPick;

        Choice(ConfigPayloads.SignalEntry signal, boolean current, Runnable onPick) {
            this.name = name(signal);
            this.where = Component.translatable("gui.create_rc.transmitter.pick." + (signal.aboard() ? "aboard" : "nearby"),
                    signal.links());
            this.pair = add(new PairView(signal.pair()));
            this.items = TransmitterUi.pairName(signal.pair());
            this.current = current;
            this.onPick = onPick;
        }

        private int textX() {
            return pair.bounds().right() + 6;
        }

        private int textRoom() {
            return bounds().right() - 4 - textX();
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return new UiSize(maxWidth, HEIGHT).constrain(maxWidth, maxHeight);
        }

        @Override
        protected void layoutChildren(Font font, UiTheme theme) {
            pair.layout(font, theme, new Bounds(bounds().x() + 2, bounds().y() + 2, PairView.WIDTH, PairView.SLOT));
        }

        @Override
        public void render(UiContext context) {
            Bounds b = bounds();
            boolean lit = isFocused() || b.contains(context.mouseX(), context.mouseY());
            UiPaint.rect(context, b, current ? RcTheme.CARD_SELECTED : lit ? RcTheme.CARD_HOVER : RcTheme.CARD);
            if (current) {
                UiPaint.outline(context, b, RcTheme.COPPER_DARK);
            }
            UiPaint.text(context, UiText.ellipsize(context.font(), name, textRoom()), textX(), b.y() + 3, RcTheme.TEXT,
                    UiTextStyle.BODY);
            UiPaint.text(context, UiText.ellipsize(context.font(), where, textRoom()), textX(), b.y() + 12, RcTheme.MUTED,
                    UiTextStyle.BODY);
            super.render(context);
        }

        @Override
        public Tooltip tooltipAt(double mouseX, double mouseY) {
            return Tooltip.of(name, items.copy().withColor(RcTheme.MUTED), where.copy().withColor(RcTheme.MUTED));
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
