package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.transmitter.TransmitterSchematic;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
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
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiScreen;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Where a Redstone Link is bound (D2): the player right-clicked a link with a transmitter in hand, and this shows the
 * link's frequency pair at the top and the transmitter of that tier drawn flat below ({@link TransmitterSchematic}),
 * every button, trigger and stick direction clickable. Pointing at a control tells what it sends now and that it will be
 * replaced; a click binds the link there and closes, Esc closes without binding. The server writes the pair
 * ({@link ConfigPayloads.Learn}).
 */
public final class TransmitterLearnScreen extends UiScreen {
    private static final int MAX_DRAWING_W = 264;
    private static final int PAD = 10;

    private final ConfigPayloads.LearnOffer offer;
    private final TransmitterTier tier;
    private final ControlLayout layout;
    private final TransmitterBindings bindings;
    private final Panel panel;
    private final Label status;

    public TransmitterLearnScreen(ConfigPayloads.LearnOffer offer) {
        this(offer, new Column(0, Alignment.CENTER, Alignment.CENTER));
    }

    private TransmitterLearnScreen(ConfigPayloads.LearnOffer offer, Column root) {
        super(Component.translatable("gui.create_rc.transmitter.learn.title"), root, TransmitterUi.THEME);
        this.offer = offer;
        TransmitterTier[] tiers = TransmitterTier.values();
        this.tier = tiers[Math.max(0, Math.min(tiers.length - 1, offer.tier()))];
        this.layout = ControlLayout.of(tier);
        this.bindings = offer.bindings();

        Column body = new Column(6, Alignment.START, Alignment.STRETCH);
        Row header = new Row(6, Alignment.START, Alignment.CENTER);
        Column titles = new Column(1, Alignment.START, Alignment.START);
        titles.add(new Label(Component.translatable("gui.create_rc.transmitter.learn.title"), TransmitterUi.TEXT));
        titles.add(new Label(Component.translatable("gui.create_rc.transmitter.tier."
                + tier.name().toLowerCase(Locale.ROOT)), TransmitterUi.COPPER));
        header.add(titles);
        header.add(Spacer.flex());
        header.add(new Label(Component.translatable("gui.create_rc.transmitter.learn.link"), TransmitterUi.MUTED));
        header.add(new PairView(offer.pair()));
        body.add(header);
        body.add(new Label(Component.translatable("gui.create_rc.transmitter.learn.hint"), TransmitterUi.MUTED));
        body.add(new Drawing());
        status = new Label(Component.empty(), TransmitterUi.MUTED);
        body.add(status);

        Row padded = new Row(0, Alignment.START, Alignment.STRETCH);
        padded.add(Spacer.fixed(PAD, 1));
        Column vertical = new Column(0, Alignment.START, Alignment.STRETCH);
        vertical.add(Spacer.fixed(1, PAD));
        vertical.add(body);
        vertical.add(Spacer.fixed(1, PAD));
        padded.add(vertical);
        padded.add(Spacer.fixed(PAD, 1));
        panel = new Panel(padded, Insets.ZERO).setBackground(TransmitterUi.PALETTE.panel());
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

    private void choose(String slotRef) {
        PacketDistributor.sendToServer(new ConfigPayloads.Learn(offer.link(), offer.mainHand(), slotRef));
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
        }
        onClose();
    }

    private void showStatus(@Nullable String slotRef) {
        if (slotRef == null) {
            status.setText(Component.empty());
            return;
        }
        FrequencyPair current = pairOf(slotRef);
        Component name = TransmitterUi.slotName(slotRef);
        status.setText(current.isEmpty()
                ? Component.translatable("gui.create_rc.transmitter.learn.free", name)
                : current.equals(offer.pair())
                ? Component.translatable("gui.create_rc.transmitter.learn.same", name)
                : Component.translatable("gui.create_rc.transmitter.learn.replace", name, TransmitterUi.pairName(current)));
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
                UiPaint.rect(context, slot, TransmitterUi.WELL);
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
        private final TransmitterSchematic schematic = TransmitterSchematic.of(tier);
        private final int scale = SchematicPainter.fitScale(tier, MAX_DRAWING_W);
        @Nullable
        private String hovered;

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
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
            UiPaint.rect(context, bounds(), TransmitterUi.WELL);
            String now = slotAt(context.mouseX(), context.mouseY()).orElse(null);
            if (!java.util.Objects.equals(now, hovered)) {
                hovered = now;
                showStatus(now);
            }
            SchematicPainter.draw(context.graphics(), schematic, left(), top(), scale, new SchematicPainter.Look() {
                @Override
                public boolean bound(String slotRef) {
                    return !pairOf(slotRef).isEmpty();
                }

                @Override
                public boolean hovered(String slotRef) {
                    return slotRef.equals(hovered);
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
            lines.add(TransmitterUi.slotName(slot.get()).copy().withColor(TransmitterUi.COPPER));
            lines.add(Component.translatable("gui.create_rc.transmitter.learn.sends", TransmitterUi.pairName(current))
                    .withColor(TransmitterUi.MUTED));
            if (!current.isEmpty() && !current.equals(offer.pair())) {
                lines.add(Component.translatable("gui.create_rc.transmitter.learn.replaced").withColor(TransmitterUi.AMBER));
            }
            return Tooltip.of(lines.toArray(Component[]::new));
        }
    }
}
