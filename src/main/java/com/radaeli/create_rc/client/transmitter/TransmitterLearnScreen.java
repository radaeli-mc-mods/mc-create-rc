package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.client.ui.TitlePlate;
import com.radaeli.create_rc.transmitter.TransmitterSchematic;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyLabels;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import com.radaeli.ruilib.compat.create.RedstoneLinkFrequencySlots;
import com.radaeli.ruilib.ui.Alignment;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Column;
import com.radaeli.ruilib.ui.Insets;
import com.radaeli.ruilib.ui.ItemRenderer;
import com.radaeli.ruilib.ui.Label;
import com.radaeli.ruilib.ui.Panel;
import com.radaeli.ruilib.ui.Row;
import com.radaeli.ruilib.ui.Spacer;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiContainer;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiScreen;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiTheme;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Where a Redstone Link is bound (D2): the player right-clicked a link with a transmitter in hand, and this shows the
 * link's frequency pair at the top and the transmitter of that tier drawn flat below ({@link TransmitterSchematic}),
 * every button, trigger and stick direction clickable, each with the key or mouse input mapped to it written on it.
 * Pointing at a control tells its input and what it sends now; a click binds the link there and closes, Esc closes
 * without binding. The server writes the pair ({@link ConfigPayloads.Learn}).
 */
public final class TransmitterLearnScreen extends UiScreen {
    private static final int MAX_DRAWING_W = 480;
    private static final int MAX_SCALE = 20;
    private static final int PAD = 6;
    private static final int HEADER_H = 22;
    /** Height the panel takes besides the drawing: header, hint and margins. */
    private static final int CHROME_H = 64;

    private final ConfigPayloads.LearnOffer offer;
    private final TransmitterTier tier;
    private final ControlLayout layout;
    private final TransmitterBindings bindings;
    private final Panel panel;

    public TransmitterLearnScreen(ConfigPayloads.LearnOffer offer) {
        this(offer, new Column(0, Alignment.CENTER, Alignment.CENTER));
    }

    private TransmitterLearnScreen(ConfigPayloads.LearnOffer offer, Column root) {
        super(Component.translatable("gui.create_rc.transmitter.learn.title"), root, RcTheme.THEME);
        this.offer = offer;
        TransmitterTier[] tiers = TransmitterTier.values();
        this.tier = tiers[Math.max(0, Math.min(tiers.length - 1, offer.tier()))];
        this.layout = ControlLayout.of(tier);
        this.bindings = offer.bindings();

        Column body = new Column(PAD, Alignment.START, Alignment.CENTER);
        body.add(new Label(Component.translatable("gui.create_rc.transmitter.learn.hint"), RcTheme.MUTED));
        body.add(new Drawing());
        Column content = new Column(0, Alignment.START, Alignment.STRETCH);
        content.add(new Header());
        Row padded = new Row(0, Alignment.CENTER, Alignment.CENTER);
        padded.add(Spacer.fixed(PAD, 1));
        padded.add(body);
        padded.add(Spacer.fixed(PAD, 1));
        content.add(Spacer.fixed(1, PAD));
        content.add(padded);
        content.add(Spacer.fixed(1, PAD));
        panel = new Panel(content, Insets.all(1));
        root.add(panel);
    }

    @Override
    public Bounds jeiGuiBounds() {
        return panel.bounds();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private FrequencyPair pairOf(String slotRef) {
        return layout.slot(slotRef).map(slot -> bindings.pair(layout, slot)).orElse(FrequencyPair.EMPTY);
    }

    /** The key, mouse motion or gamepad stick that drives a control, or null when nothing does. */
    @Nullable
    private Input inputOf(String slotRef) {
        ControlLayout.Slot slot = layout.slot(slotRef).orElse(null);
        if (slot == null) {
            return null;
        }
        if (slot.isAxis()) {
            AxisSource source = bindings.axis(layout, slot.id()).source();
            if (source.kind() != AxisSource.Kind.KEYS) {
                boolean positive = slot.kind() == ControlLayout.SlotKind.AXIS_POSITIVE;
                String arrow = KeyLabels.mouseArrow(source, positive);
                Component name = TransmitterUi.sourceName(source);
                return new Input(arrow.isEmpty() ? name : name.copy().append(" " + arrow),
                        KeyLabels.sourceName(source, positive));
            }
        }
        KeyRef key = bindings.key(layout, slot);
        if (key.isNone()) {
            return null;
        }
        Component name = TransmitterUi.keyName(key);
        return new Input(name, KeyLabels.shortName(key, name.getString()));
    }

    /** The control's name, followed by its input when it has one: "RB - Space". */
    private Component controlName(String slotRef) {
        Component name = TransmitterUi.slotName(slotRef);
        Input input = inputOf(slotRef);
        return input == null ? name
                : Component.translatable("gui.create_rc.transmitter.learn.named", name, input.name());
    }

    private void choose(String slotRef) {
        PacketDistributor.sendToServer(new ConfigPayloads.Learn(offer.link(), offer.mainHand(), slotRef));
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
        }
        onClose();
    }

    /** An input of a control: its full name, and the few characters drawn on the control. */
    private record Input(Component name, String label) {
    }

    /** The title, with the link's pair at its right. */
    private final class Header extends UiContainer {
        private final TitlePlate plate = add(new TitlePlate(getTitle()));
        private final PairView pair = add(new PairView(offer.pair()));

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return new UiSize(plate.measure(font, theme, maxWidth, HEADER_H).width() + 44, HEADER_H).constrain(maxWidth, maxHeight);
        }

        @Override
        protected void layoutChildren(Font font, UiTheme theme) {
            Bounds b = bounds();
            pair.layout(font, theme, new Bounds(b.right() - 40, b.y() + 1, 38, 18));
            plate.layout(font, theme, new Bounds(b.x(), b.y(), b.width() - 44, HEADER_H));
        }

        @Override
        public void render(UiContext context) {
            Bounds b = bounds();
            UiPaint.rect(context, b, RcTheme.CARD);
            UiPaint.rect(context, new Bounds(b.x(), b.bottom() - 1, b.width(), 1), RcTheme.EDGE);
            super.render(context);
        }
    }

    /** The link's pair, red then blue, like Create's frequency slots. */
    private static final class PairView extends UiComponent {
        private static final int SLOT = RedstoneLinkFrequencySlots.DEFAULT_SLOT_SIZE;
        private final FrequencyPair pair;

        PairView(FrequencyPair pair) {
            this.pair = pair;
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return new UiSize(SLOT * 2 + 2, SLOT).constrain(maxWidth, maxHeight);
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
            return new Bounds(bounds().x() + part * (SLOT + 2), bounds().y(), SLOT, SLOT);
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

    /** The transmitter drawn flat; a click on a control binds the link there. */
    private final class Drawing extends UiComponent {
        private final TransmitterSchematic schematic = TransmitterSchematic.chooser(tier);
        /** Set when measured, from the room the window leaves. */
        private int scale = 2;
        @Nullable
        private String hovered;

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            Window window = Minecraft.getInstance().getWindow();
            scale = SchematicPainter.fitScale(schematic,
                    Math.min(MAX_DRAWING_W, window.getGuiScaledWidth() - PAD * 2 - 24),
                    window.getGuiScaledHeight() - CHROME_H, MAX_SCALE);
            return new UiSize(SchematicPainter.width(schematic, scale) + 8, SchematicPainter.height(schematic, scale) + 8)
                    .constrain(maxWidth, maxHeight);
        }

        private int left() {
            return bounds().x() + (bounds().width() - SchematicPainter.width(schematic, scale)) / 2;
        }

        private int top() {
            return bounds().y() + 4;
        }

        private Optional<String> slotAt(double mouseX, double mouseY) {
            if (!bounds().contains(mouseX, mouseY)) {
                return Optional.empty();
            }
            return SchematicPainter.slotAt(schematic, left(), top(), scale, mouseX, mouseY);
        }

        @Override
        public void render(UiContext context) {
            UiPaint.rect(context, bounds(), RcTheme.WELL);
            hovered = slotAt(context.mouseX(), context.mouseY()).orElse(null);
            SchematicPainter.draw(context.graphics(), schematic, left(), top(), scale, new SchematicPainter.Look() {
                @Override
                public boolean bound(String slotRef) {
                    return !pairOf(slotRef).isEmpty();
                }

                @Override
                public boolean hovered(String slotRef) {
                    return slotRef.equals(hovered);
                }

                @Override
                public String label(String slotRef) {
                    Input input = inputOf(slotRef);
                    return input == null ? "" : input.label();
                }
            });
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) {
                return false;
            }
            Optional<String> slot = slotAt(mouseX, mouseY);
            slot.ifPresent(TransmitterLearnScreen.this::choose);
            return slot.isPresent();
        }

        @Override
        public Tooltip tooltipAt(double mouseX, double mouseY) {
            Optional<String> slot = slotAt(mouseX, mouseY);
            if (slot.isEmpty()) {
                return null;
            }
            FrequencyPair current = pairOf(slot.get());
            List<Component> lines = new ArrayList<>();
            lines.add(controlName(slot.get()).copy().withColor(RcTheme.COPPER));
            if (current.isEmpty()) {
                lines.add(Component.translatable("gui.create_rc.transmitter.learn.free").withColor(RcTheme.GREEN));
            } else if (current.equals(offer.pair())) {
                lines.add(Component.translatable("gui.create_rc.transmitter.learn.same").withColor(RcTheme.MUTED));
            } else {
                lines.add(Component.translatable("gui.create_rc.transmitter.learn.replaces", TransmitterUi.pairName(current))
                        .withColor(RcTheme.AMBER));
            }
            return Tooltip.of(lines.toArray(Component[]::new));
        }
    }
}
