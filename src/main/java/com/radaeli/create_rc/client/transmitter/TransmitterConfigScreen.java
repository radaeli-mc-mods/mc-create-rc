package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
import com.radaeli.create_rc.transmitter.TransmitterRig;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.Transmitters;
import com.radaeli.create_rc.transmitter.bindings.AxisBinding;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.config.ImportSources;
import com.radaeli.create_rc.transmitter.control.AxisDriver;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.control.Travel;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import com.radaeli.ruilib.compat.create.RedstoneLinkFrequencySlots;
import com.radaeli.ruilib.ui.AbsoluteLayout;
import com.radaeli.ruilib.ui.Alignment;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Button;
import com.radaeli.ruilib.ui.Column;
import com.radaeli.ruilib.ui.InventoryGrid;
import com.radaeli.ruilib.ui.ItemSlot;
import com.radaeli.ruilib.ui.Label;
import com.radaeli.ruilib.ui.Panel;
import com.radaeli.ruilib.ui.ScrollView;
import com.radaeli.ruilib.ui.SegmentedControl;
import com.radaeli.ruilib.ui.Stepper;
import com.radaeli.ruilib.ui.Toast;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiContainer;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiScreen;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Organises a transmitter's commands (phases 11 and 12, migrated to R-UI in A2): one row per control, with its key and
 * its frequency pair as Create's red/blue {@link RedstoneLinkFrequencySlots}. The pair is filled by dragging (or
 * clicking) an item from the inventory picker at the bottom, or by dragging one from JEI; right-click, Delete or
 * Backspace clear an item. Every change is a request to the server ({@code TransmitterConfigService}), which edits the
 * stack where it is carried and answers with a fresh {@link ConfigPayloads.View}: the screen only ever shows the stack
 * as the server has it.
 *
 * <ul>
 *     <li>Click the key box, then press a key or a mouse button; Backspace unbinds, Esc cancels.</li>
 *     <li>Drag a row by its name onto another to swap their pairs (a button's can go to an axis direction and back);
 *     the small T makes a button a toggle; the x clears the row.</li>
 *     <li>The import slot copies a Linked Controller, a Tweaked Controller or a Linked Typewriter taken from the
 *     inventory picker (the original stays where it is); Discover fills free buttons from the receivers of the bound
 *     vehicle. Their results come as toasts; the line under the list keeps the last one, with the details on hover.</li>
 * </ul>
 *
 * <p>The right column shows the transmitter itself, turning slowly, with the control under the mouse pressed and lit,
 * and below it the settings of the selected axis. Binding a Redstone Link is done in the world, by right-clicking the
 * link with the transmitter in hand ({@link TransmitterLearnScreen}).
 */
public final class TransmitterConfigScreen extends UiScreen {
    private static final int W = 330;
    private static final int H = 266;
    private static final int LIST_X = 8;
    private static final int LIST_Y = 48;
    private static final int LIST_W = 200;
    private static final int LIST_H = 118;
    private static final int SIDE_X = 214;
    private static final int SIDE_W = 108;
    private static final int MODEL_Y = 30;
    private static final int MODEL_H = 58;
    private static final int SETTINGS_Y = 92;
    private static final int REPORT_Y = 170;
    private static final int GRID_Y = 184;
    private static final int ROW_H = 20;

    private enum Tab { BUTTONS, KEYPAD, AXES }

    private final int session;
    private final TransmitterTier tier;
    private final ControlLayout layout;
    private TransmitterBindings bindings;
    /** True while the screen writes server values into its own components, so their callbacks send nothing. */
    private boolean syncing;

    private final Panel panel;
    private final ScrollView list = new ScrollView(1);
    private final List<BindingRow> rows = new ArrayList<>();
    private final AbsoluteLayout settings = new AbsoluteLayout();
    private final ItemSlot importSlot = new ItemSlot();
    private final Label report = new Label(Component.empty(), TransmitterUi.MUTED);
    private Tab tab = Tab.BUTTONS;
    /** The inventory slot the picker last took an item from, or -1. */
    private int lastPicked = -1;

    /** The slot whose key is being captured, or null. */
    @Nullable
    private String capturing;
    /** The row dragged by its name, or null. */
    @Nullable
    private String dragging;
    /** The axis whose settings the side shows. */
    @Nullable
    private String selectedAxis;
    /** The control under the mouse, for the model. */
    @Nullable
    private ControlLayout.Slot hovered;

    private final List<Stepper<?>> axisSteppers = new ArrayList<>();
    private Stepper<AxisSource> sourceStepper;
    private Stepper<Travel> travelStepper;
    private Stepper<Integer> sensitivityStepper;
    private Stepper<Integer> deadZoneStepper;
    private Stepper<Boolean> springStepper;
    private Stepper<Integer> delayStepper;

    public TransmitterConfigScreen(ConfigPayloads.View view) {
        this(view, new Column(0, Alignment.CENTER, Alignment.CENTER), new AbsoluteLayout());
    }

    private TransmitterConfigScreen(ConfigPayloads.View view, Column root, AbsoluteLayout body) {
        super(Component.translatable("container.create_rc.transmitter_config"), root, TransmitterUi.THEME);
        this.session = view.session();
        TransmitterTier[] tiers = TransmitterTier.values();
        this.tier = tiers[Math.max(0, Math.min(tiers.length - 1, view.tier()))];
        this.layout = ControlLayout.of(tier);
        this.bindings = view.bindings();

        body.setPreferredSize(W, H);
        body.addAt(new Label(getTitle(), TransmitterUi.TEXT), new Bounds(8, 7, 150, 10));
        body.addAt(new Label(Component.translatable("gui.create_rc.transmitter.tier." + tier.name().toLowerCase(Locale.ROOT)),
                TransmitterUi.COPPER), new Bounds(8, 18, 150, 10));

        body.addAt(new Label(Component.translatable("gui.create_rc.transmitter.import"), TransmitterUi.MUTED),
                new Bounds(W - 166, 11, 50, 10));
        importSlot.setPreferredSize(18, 18);
        importSlot.tooltip(Component.translatable("gui.create_rc.transmitter.import.hint"));
        importSlot.setOnItemChanged(this::importChanged);
        body.addAt(importSlot, new Bounds(W - 120, 6, 18, 18));
        Button discover = new Button(Component.translatable("gui.create_rc.transmitter.discover"),
                () -> send(new ConfigPayloads.Discover(session)));
        discover.tooltip(Component.translatable("gui.create_rc.transmitter.discover.hint"));
        body.addAt(discover, new Bounds(W - 96, 6, 88, 18));

        List<SegmentedControl.Option<Tab>> options = new ArrayList<>();
        options.add(new SegmentedControl.Option<>(Tab.BUTTONS, Component.translatable("gui.create_rc.transmitter.tab.buttons")));
        if (layout.buttonCount() > layout.bodyButtonCount()) {
            options.add(new SegmentedControl.Option<>(Tab.KEYPAD, Component.translatable("gui.create_rc.transmitter.tab.keypad")));
        }
        options.add(new SegmentedControl.Option<>(Tab.AXES, Component.translatable("gui.create_rc.transmitter.tab.axes")));
        body.addAt(new SegmentedControl<>(options, Tab.BUTTONS, this::selectTab),
                new Bounds(LIST_X, 29, 58 * options.size(), 16));

        body.addAt(new ListWell(list), new Bounds(LIST_X, LIST_Y, LIST_W, LIST_H));
        body.addAt(new ModelView(), new Bounds(SIDE_X, MODEL_Y, SIDE_W, MODEL_H));
        body.addAt(settings, new Bounds(SIDE_X, SETTINGS_Y, SIDE_W, REPORT_Y - SETTINGS_Y - 2));
        report.setOverflow(UiText.Overflow.ELLIPSIS, 1);
        body.addAt(report, new Bounds(LIST_X, REPORT_Y, W - 16, 10));

        InventoryGrid grid = InventoryGrid.playerInventory().setColumns(9).setSlotSize(18).setGap(0)
                .setOnItemPickedWithSlot((display, stack) -> lastPicked = display < 27 ? display + 9 : display - 27);
        body.addAt(grid, new Bounds((W - 162) / 2, GRID_Y, 162, H - GRID_Y - 4));

        panel = new Panel(body, com.radaeli.ruilib.ui.Insets.ZERO).setBackground(TransmitterUi.PALETTE.panel());
        root.add(panel);
        buildSettings();
        fillList();
    }

    /** Whether this is the screen of configuration session {@code id}. */
    public boolean isFor(int id) {
        return session == id;
    }

    @Override
    public Bounds jeiGuiBounds() {
        return panel.bounds();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        send(new ConfigPayloads.CloseConfig(session));
        super.removed();
    }

    /* Server answers. */

    /** A fresh view from the server. */
    public void update(ConfigPayloads.View view) {
        if (view.session() != session) {
            return;
        }
        bindings = view.bindings();
        syncing = true;
        try {
            rows.forEach(BindingRow::refresh);
            refreshSettings();
        } finally {
            syncing = false;
        }
    }

    public void importReport(ConfigPayloads.ImportReport importReport) {
        int left = importReport.leftOut().size();
        Component message = left == 0
                ? Component.translatable("gui.create_rc.transmitter.imported", importReport.imported())
                : Component.translatable("gui.create_rc.transmitter.imported_left", importReport.imported(), left);
        List<Component> details = new ArrayList<>();
        if (left > 0) {
            details.add(Component.translatable("gui.create_rc.transmitter.left_out").withColor(TransmitterUi.AMBER));
            for (ConfigPayloads.LeftOut out : importReport.leftOut()) {
                MutableComponent line = Component.literal("· " + out.source());
                if (!out.key().isNone()) {
                    line.append(" [").append(TransmitterUi.keyName(out.key())).append("]");
                }
                details.add(line.withColor(TransmitterUi.MUTED));
            }
        }
        toastHost().show(left == 0 ? Toast.success(message) : Toast.warning(message));
        showReport(message, details);
        syncing = true;
        try {
            importSlot.clear();
        } finally {
            syncing = false;
        }
    }

    public void discoveryResult(ConfigPayloads.DiscoveryResult discovery) {
        Component message = Component.translatable("gui.create_rc.transmitter.discovered", discovery.added(),
                discovery.found());
        toastHost().show(discovery.added() > 0 ? Toast.success(message) : Toast.info(message));
        showReport(message, List.of(Component.translatable("gui.create_rc.transmitter.discovery_detail",
                discovery.found(), discovery.added(), discovery.alreadyBound(), discovery.notFit())
                .withColor(TransmitterUi.MUTED)));
    }

    private void showReport(Component message, List<Component> details) {
        report.setText(Component.translatable("gui.create_rc.transmitter.last_report", message));
        List<Component> lines = new ArrayList<>();
        lines.add(message);
        lines.addAll(details);
        report.tooltip(Tooltip.of(lines.toArray(Component[]::new)));
    }

    /* Requests. */

    private void send(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    private void playClick() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F));
        }
    }

    /** An item landed in the import slot: import the inventory stack it came from. */
    private void importChanged(ItemStack stack) {
        if (syncing || stack.isEmpty() || minecraft == null || minecraft.player == null) {
            return;
        }
        Inventory inventory = minecraft.player.getInventory();
        int slot = -1;
        if (lastPicked >= 0 && ItemStack.isSameItemSameComponents(inventory.getItem(lastPicked), stack)) {
            slot = lastPicked;
        } else {
            for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
                if (ItemStack.isSameItemSameComponents(inventory.getItem(i), stack)) {
                    slot = i;
                    break;
                }
            }
        }
        Component problem = !ImportSources.isImportable(stack, tier)
                ? Component.translatable("gui.create_rc.transmitter.import.not_importable")
                : slot < 0 ? Component.translatable("gui.create_rc.transmitter.import.not_carried") : null;
        if (problem != null) {
            toastHost().show(Toast.warning(problem));
            syncing = true;
            try {
                importSlot.clear();
            } finally {
                syncing = false;
            }
            return;
        }
        send(new ConfigPayloads.Import(session, slot));
    }

    /* Tabs and rows. */

    private void selectTab(Tab next) {
        tab = next;
        capturing = null;
        fillList();
        refreshSettings();
        list.setScrollOffset(0);
        if (font != null) {
            layoutRoot(theme());
        }
    }

    private void fillList() {
        for (BindingRow row : rows) {
            list.remove(row);
        }
        rows.clear();
        for (ControlLayout.Slot slot : layout.slots()) {
            boolean keypad = slot.kind() == ControlLayout.SlotKind.BUTTON && layout.button(slot.id()).keypad();
            boolean show = switch (tab) {
                case BUTTONS -> slot.kind() == ControlLayout.SlotKind.BUTTON && !keypad;
                case KEYPAD -> keypad;
                case AXES -> slot.isAxis();
            };
            if (show) {
                BindingRow row = new BindingRow(slot);
                rows.add(row);
                list.add(row);
            }
        }
        syncing = true;
        try {
            rows.forEach(BindingRow::refresh);
        } finally {
            syncing = false;
        }
    }

    /** How far the control of {@code slot} is held right now on the worn transmitter. */
    private float livePress(ControlLayout.Slot slot) {
        if (minecraft == null || minecraft.player == null) {
            return 0F;
        }
        float value = slot.isAxis() ? TransmitterPoses.axis(minecraft.player.getUUID(), slot.id())
                : TransmitterPoses.press(minecraft.player.getUUID(), slot.id());
        return switch (slot.kind()) {
            case BUTTON -> value;
            case AXIS_POSITIVE -> Math.max(0F, value);
            case AXIS_NEGATIVE -> Math.max(0F, -value);
        };
    }

    /* Axis settings. */

    private void buildSettings() {
        AxisBinding axis = currentAxis();
        List<AxisSource> sources = new ArrayList<>(List.of(AxisSource.KEYS, AxisSource.of(1, 0), AxisSource.of(2, 0)));
        for (int i = 0; i < AxisSource.GAMEPAD_AXES; i++) {
            sources.add(AxisSource.of(AxisSource.Kind.GAMEPAD_AXIS.ordinal(), i));
        }
        sourceStepper = Stepper.ofOptions(setting("source"), sources, axis.source(), TransmitterConfigScreen::sourceName,
                Component.empty(), true, value -> sendAxis());
        travelStepper = Stepper.ofOptions(setting("travel"), List.of(Travel.values()), axis.travel(),
                travel -> Component.translatable("gui.create_rc.transmitter.travel." + travel.name().toLowerCase(Locale.ROOT)),
                Component.empty(), true, value -> sendAxis());
        sensitivityStepper = Stepper.ofRange(setting("sensitivity"), AxisDriver.MIN_SENSITIVITY,
                AxisDriver.MAX_SENSITIVITY, 1, axis.sensitivity(), value -> Component.literal(String.valueOf(value)),
                value -> sendAxis());
        deadZoneStepper = Stepper.ofRange(setting("dead_zone"), 0, AxisDriver.MAX_DEAD_ZONE, 1, axis.deadZone(),
                value -> Component.literal(String.valueOf(value)), value -> sendAxis());
        springStepper = Stepper.ofOptions(setting("spring"), List.of(Boolean.TRUE, Boolean.FALSE), axis.springBack(),
                on -> Component.translatable(on ? "gui.create_rc.transmitter.on" : "gui.create_rc.transmitter.off"),
                Component.empty(), true, value -> sendAxis());
        delayStepper = Stepper.ofRange(setting("spring_delay"), 0, AxisDriver.MAX_SPRING_DELAY_MS, 100,
                axis.springDelayMs(), value -> Component.literal(value + "ms"), value -> sendAxis());
        axisSteppers.addAll(List.of(sourceStepper, travelStepper, sensitivityStepper, deadZoneStepper, springStepper,
                delayStepper));
        axisName = new Label(Component.empty(), TransmitterUi.COPPER);
        axisName.setOverflow(UiText.Overflow.ELLIPSIS, 1);
        axisHint = new Label(Component.translatable("gui.create_rc.transmitter.pick_axis"), TransmitterUi.MUTED);
        axisHint.setOverflow(UiText.Overflow.WRAP, 5);
        refreshSettings();
    }

    private Label axisName;
    private Label axisHint;

    private static Component setting(String key) {
        return Component.translatable("gui.create_rc.transmitter.setting." + key);
    }

    private AxisBinding currentAxis() {
        String id = selectedAxis != null ? selectedAxis : layout.axes().get(0).id();
        return bindings.axis(layout, id);
    }

    /** Shows the selected axis's settings, the hint to pick one on the axes tab, or nothing on the other tabs. */
    private void refreshSettings() {
        boolean shown = tab == Tab.AXES && selectedAxis != null;
        for (UiComponent child : List.copyOf(settings.children())) {
            settings.remove(child);
        }
        if (shown) {
            settings.addAt(axisName, new Bounds(0, 0, SIDE_W, 10));
            for (int i = 0; i < axisSteppers.size(); i++) {
                settings.addAt(axisSteppers.get(i), new Bounds(0, 11 + i * 12, SIDE_W, 12));
            }
            axisName.setText(Component.translatable("transmitter.create_rc.input." + selectedAxis));
            AxisBinding axis = currentAxis();
            sourceStepper.setValue(axis.source());
            travelStepper.setValue(axis.travel());
            sensitivityStepper.setValue(axis.sensitivity());
            deadZoneStepper.setValue(axis.deadZone());
            springStepper.setValue(axis.springBack());
            delayStepper.setValue(axis.springDelayMs());
            travelStepper.setEnabled(!layout.axis(selectedAxis).positiveOnly());
        } else if (tab == Tab.AXES) {
            settings.addAt(axisHint, new Bounds(0, 0, SIDE_W, 50));
        }
        if (font != null) {
            layoutRoot(theme());
        }
    }

    private void sendAxis() {
        if (syncing || selectedAxis == null) {
            return;
        }
        AxisSource source = sourceStepper.value();
        send(new ConfigPayloads.SetAxis(session, selectedAxis, source.kind().ordinal(), source.gamepadAxis(),
                travelStepper.value().ordinal(), sensitivityStepper.value(), deadZoneStepper.value(),
                springStepper.value(), delayStepper.value()));
    }

    private static Component sourceName(AxisSource source) {
        return TransmitterUi.sourceName(source);
    }

    /** Shows the settings of the axis {@code slot} is a direction of; a button leaves them as they are. */
    private void selectAxis(ControlLayout.Slot slot) {
        if (!slot.isAxis() || slot.id().equals(selectedAxis)) {
            return;
        }
        selectedAxis = slot.id();
        syncing = true;
        try {
            refreshSettings();
        } finally {
            syncing = false;
        }
    }

    /* Input: key capture and row dragging. */

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        hovered = null;
        super.render(graphics, mouseX, mouseY, partialTick);
        if (dragging != null) {
            Component name = TransmitterUi.slotName(dragging);
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 400);
            int w = font.width(name) + 6;
            graphics.fill(mouseX + 4, mouseY - 2, mouseX + 4 + w, mouseY + 10, 0xE0171B23);
            graphics.drawString(font, name, mouseX + 7, mouseY, TransmitterUi.COPPER, false);
            graphics.pose().popPose();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (capturing != null) {
            // A mouse button while capturing binds that button, unless it is a left click on a key box.
            boolean onKeyBox = button == 0 && root().hitTest(mouseX, mouseY) instanceof KeyBox;
            if (!onKeyBox) {
                send(new ConfigPayloads.SetKey(session, capturing, KeyRef.mouse(button)));
                capturing = null;
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging != null) {
            String from = dragging;
            dragging = null;
            if (root().hitTest(mouseX, mouseY) instanceof NameHandle target && !target.slot.ref().equals(from)) {
                send(new ConfigPayloads.Swap(session, from, target.slot.ref()));
                playClick();
            }
            super.mouseReleased(mouseX, mouseY, button);
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (capturing != null) {
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE) {
                send(new ConfigPayloads.SetKey(session, capturing, KeyRef.NONE));
            } else if (keyCode != GLFW.GLFW_KEY_ESCAPE) {
                send(new ConfigPayloads.SetKey(session, capturing, KeyRef.key(keyCode)));
            }
            capturing = null;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /* Components. */

    /** The list's dark well. */
    private static final class ListWell extends UiContainer {
        private final ScrollView view;

        ListWell(ScrollView view) {
            this.view = view;
            add(view);
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return UiSize.ZERO;
        }

        @Override
        protected void layoutChildren(Font font, UiTheme theme) {
            Bounds b = bounds();
            view.layout(font, theme, new Bounds(b.x() + 2, b.y() + 2, b.width() - 4, b.height() - 4));
        }

        @Override
        public void render(UiContext context) {
            UiPaint.rect(context, bounds(), TransmitterUi.WELL);
            super.render(context);
        }
    }

    /**
     * One control: its name (a handle to drag onto another row), its key, its frequency pair, the toggle for buttons
     * and the clear button. The controls are anchored to the right at fixed widths and the name takes what is left,
     * which on the axes tab includes the toggle's place.
     */
    private final class BindingRow extends UiContainer {
        /** Wide enough for "Mouse X". */
        private static final int KEY_W = 44;
        private static final int CLEAR_W = 8;
        private static final int TOGGLE_W = 10;
        private static final int FREQUENCY_W = 18 * 2 + 2;

        private final ControlLayout.Slot slot;
        private final KeyBox key;
        private final RedstoneLinkFrequencySlots frequency = new RedstoneLinkFrequencySlots();
        @Nullable
        private final ToggleChip toggle;

        BindingRow(ControlLayout.Slot slot) {
            this.slot = slot;
            add(new NameHandle(slot));
            key = add(new KeyBox(slot));
            frequency.setOnFrequencyChanged(this::frequencyChanged);
            add(frequency);
            toggle = slot.kind() == ControlLayout.SlotKind.BUTTON ? add(new ToggleChip(slot)) : null;
            add(new ClearChip(slot));
            setPreferredSize(null, ROW_H);
        }

        void refresh() {
            FrequencyPair pair = bindings.pair(layout, slot);
            frequency.setFrequency(pair.first(), pair.second());
        }

        private void frequencyChanged(ItemStack first, ItemStack second) {
            if (syncing) {
                return;
            }
            FrequencyPair pair = bindings.pair(layout, slot);
            if (!ItemStack.isSameItemSameComponents(pair.first(), first)) {
                send(new ConfigPayloads.SetFrequency(session, slot.ref(), 0, first));
            }
            if (!ItemStack.isSameItemSameComponents(pair.second(), second)) {
                send(new ConfigPayloads.SetFrequency(session, slot.ref(), 1, second));
            }
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return new UiSize(LIST_W - 8, ROW_H).constrain(maxWidth, maxHeight);
        }

        @Override
        protected void layoutChildren(Font font, UiTheme theme) {
            Bounds b = bounds();
            int y = b.y();
            List<UiComponent> children = children();
            int x = b.right() - 1 - CLEAR_W;
            children.get(children.size() - 1).layout(font, theme, new Bounds(x, y + 5, CLEAR_W, 10));
            if (toggle != null) {
                x -= TOGGLE_W + 2;
                toggle.layout(font, theme, new Bounds(x, y + 5, TOGGLE_W, 10));
            }
            x -= FREQUENCY_W + 2;
            frequency.layout(font, theme, new Bounds(x, y + 1, FREQUENCY_W, 18));
            x -= KEY_W + 3;
            key.layout(font, theme, new Bounds(x, y + 3, KEY_W, 13));
            children.get(0).layout(font, theme, new Bounds(b.x(), y, x - 2 - b.x(), ROW_H - 1));
        }

        @Override
        public void render(UiContext context) {
            boolean hover = bounds().contains(context.mouseX(), context.mouseY());
            if (hover) {
                hovered = slot;
            }
            boolean selected = slot.isAxis() && slot.id().equals(selectedAxis);
            UiPaint.rect(context, bounds(), hover || selected ? TransmitterUi.ROW_HOVER : TransmitterUi.ROW);
            if (selected) {
                UiPaint.rect(context, new Bounds(bounds().x(), bounds().y(), 1, bounds().height()), TransmitterUi.COPPER);
            }
            super.render(context);
        }
    }

    /** A row's name; press and drag it onto another row to swap their pairs; on an axis it selects the axis. */
    private final class NameHandle extends UiComponent {
        private final ControlLayout.Slot slot;

        NameHandle(ControlLayout.Slot slot) {
            this.slot = slot;
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return UiSize.ZERO;
        }

        @Override
        public void render(UiContext context) {
            boolean live = livePress(slot) > 0.5F;
            boolean target = dragging != null && bounds().contains(context.mouseX(), context.mouseY());
            int color = live ? TransmitterUi.RED : target ? TransmitterUi.COPPER : TransmitterUi.TEXT;
            List<FormattedCharSequence> lines =
                    context.font().split(TransmitterUi.slotName(slot), bounds().width() - 5);
            int shown = Math.min(2, lines.size());
            int top = bounds().y() + (shown > 1 ? 2 : 6);
            for (int i = 0; i < shown; i++) {
                context.graphics().drawString(context.font(), lines.get(i), bounds().x() + 4, top + i * 9, color, false);
            }
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) {
                return false;
            }
            selectAxis(slot);
            dragging = slot.ref();
            return true;
        }

        @Override
        public boolean mouseReleased(double mouseX, double mouseY, int button) {
            return true;
        }

        @Override
        public Tooltip tooltipAt(double mouseX, double mouseY) {
            return Tooltip.of(TransmitterUi.slotName(slot),
                    Component.translatable("gui.create_rc.transmitter.row.hint").withColor(TransmitterUi.MUTED));
        }
    }

    /**
     * The key of a slot; click it, then press a key or a mouse button. On an axis read from the mouse or a gamepad the
     * keys do nothing, so it names that source instead and a click only selects the axis.
     */
    private final class KeyBox extends UiComponent {
        private final ControlLayout.Slot slot;

        KeyBox(ControlLayout.Slot slot) {
            this.slot = slot;
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return UiSize.ZERO;
        }

        /** What moves this slot's axis in place of keys, or null. */
        @Nullable
        private AxisSource source() {
            if (!slot.isAxis()) {
                return null;
            }
            AxisSource source = bindings.axis(layout, slot.id()).source();
            return source.kind() == AxisSource.Kind.KEYS ? null : source;
        }

        @Override
        public void render(UiContext context) {
            Bounds b = bounds();
            AxisSource source = source();
            boolean capture = slot.ref().equals(capturing);
            boolean hover = b.contains(context.mouseX(), context.mouseY());
            UiPaint.rect(context, b, capture ? TransmitterUi.AMBER : hover ? TransmitterUi.EDGE_LIGHT : TransmitterUi.EDGE);
            UiPaint.rect(context, new Bounds(b.x() + 1, b.y() + 1, b.width() - 2, b.height() - 2), TransmitterUi.WELL);
            KeyRef key = bindings.key(layout, slot);
            Component text;
            int color;
            if (source != null) {
                text = sourceName(source);
                color = TransmitterUi.COPPER;
            } else if (capture) {
                text = Component.literal(Util.getMillis() / 300 % 2 == 0 ? "> _ <" : ">   <");
                color = TransmitterUi.AMBER;
            } else {
                text = TransmitterUi.keyName(key);
                color = key == null || key.isNone() ? 0xFF6A6460 : TransmitterUi.COBALT;
            }
            String shown = context.font().plainSubstrByWidth(text.getString(), b.width() - 4);
            context.graphics().drawString(context.font(), shown, b.x() + (b.width() - context.font().width(shown)) / 2,
                    b.y() + 3, color, false);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) {
                return false;
            }
            if (source() != null) {
                selectAxis(slot);
                return true;
            }
            capturing = slot.ref();
            return true;
        }

        @Override
        public Tooltip tooltipAt(double mouseX, double mouseY) {
            AxisSource source = source();
            if (source != null) {
                return Tooltip.of(Component.translatable("gui.create_rc.transmitter.key.source_hint",
                        sourceName(source)));
            }
            return Tooltip.of(Component.translatable(slot.ref().equals(capturing)
                    ? "gui.create_rc.transmitter.press_key" : "gui.create_rc.transmitter.key.hint"));
        }
    }

    /** The small T that makes a button a toggle. */
    private final class ToggleChip extends UiComponent {
        private final ControlLayout.Slot slot;

        ToggleChip(ControlLayout.Slot slot) {
            this.slot = slot;
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return UiSize.ZERO;
        }

        @Override
        public void render(UiContext context) {
            boolean on = bindings.button(layout, slot.id()).toggle();
            Bounds b = bounds();
            UiPaint.rect(context, b, on ? TransmitterUi.COPPER : TransmitterUi.EDGE);
            context.graphics().drawString(context.font(), "T", b.x() + 2, b.y() + 1,
                    on ? TransmitterUi.WELL : TransmitterUi.MUTED, false);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) {
                return false;
            }
            send(new ConfigPayloads.ToggleButton(session, slot.ref()));
            playClick();
            return true;
        }

        @Override
        public Tooltip tooltipAt(double mouseX, double mouseY) {
            return Tooltip.of(Component.translatable("gui.create_rc.transmitter.toggle.hint"));
        }
    }

    /** The x that clears a row. */
    private final class ClearChip extends UiComponent {
        private final ControlLayout.Slot slot;

        ClearChip(ControlLayout.Slot slot) {
            this.slot = slot;
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return UiSize.ZERO;
        }

        @Override
        public void render(UiContext context) {
            Bounds b = bounds();
            boolean hover = b.contains(context.mouseX(), context.mouseY());
            context.graphics().drawString(context.font(), "x", b.x() + 1, b.y() + 1,
                    hover ? TransmitterUi.RED : TransmitterUi.EDGE_LIGHT, false);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button != 0) {
                return false;
            }
            send(new ConfigPayloads.Clear(session, slot.ref()));
            playClick();
            return true;
        }

        @Override
        public Tooltip tooltipAt(double mouseX, double mouseY) {
            return Tooltip.of(Component.translatable("gui.create_rc.transmitter.clear.hint"));
        }
    }

    /** The transmitter turning slowly, the control under the mouse pressed and lit. */
    private final class ModelView extends UiComponent {
        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return UiSize.ZERO;
        }

        @Override
        public void render(UiContext context) {
            UiPaint.rect(context, bounds(), TransmitterUi.WELL);
            ControlLayout.Slot shown = hovered;
            float[] sticks = new float[4];
            if (shown != null && shown.isAxis()) {
                float sign = shown.kind() == ControlLayout.SlotKind.AXIS_POSITIVE ? 1F : -1F;
                int index = switch (shown.id()) {
                    case "left_x" -> 0;
                    case "left_y" -> 1;
                    case "right_x" -> 2;
                    case "right_y" -> 3;
                    default -> -1;
                };
                if (index >= 0) {
                    sticks[index] = sign;
                }
            }
            String highlighted = shown == null ? null : shown.id();
            TransmitterControls.Pose pose = new TransmitterControls.Pose() {
                @Override
                public float press(String input) {
                    return input.equals(highlighted) ? 1F : 0F;
                }

                @Override
                public boolean keypad(int key) {
                    return ControlLayout.keypadId(key).equals(highlighted);
                }

                @Override
                public int bars() {
                    return 4;
                }
            };
            float keypad = tier.shape().hasKeypad() && tab == Tab.KEYPAD ? 1F : 0F;
            TransmitterMotion.Frame frame = new TransmitterMotion.Frame(1F, 0F, 0F, 0F, 0F, 0F, keypad, 1F, 1F, 1F, 1F,
                    0F, 0F, 0F, 0F, 0F, 1F, 0F);
            float scale = keypad > 0F ? 30F : 46F;
            GuiGraphics graphics = context.graphics();
            graphics.enableScissor(bounds().x(), bounds().y(), bounds().right(), bounds().bottom());
            PoseStack matrices = graphics.pose();
            matrices.pushPose();
            matrices.translate(bounds().centerX(), bounds().centerY() + 6F, 150F);
            matrices.scale(scale, -scale, scale);
            matrices.mulPose(Axis.XP.rotationDegrees(50F));
            matrices.mulPose(Axis.YP.rotationDegrees((float) Math.sin(Util.getMillis() / 1800.0) * 18F));
            Lighting.setupFor3DItems();
            TransmitterRenderer.draw(matrices, graphics.bufferSource(), LightTexture.FULL_BRIGHT, look(), true,
                    new TransmitterRig.Placement(0F, 0F, 0F, 0F, 0F, 0F), 1F, 1F, frame, sticks, pose);
            graphics.flush();
            matrices.popPose();
            Lighting.setupForFlatItems();
            graphics.disableScissor();
        }

        /** The look of the transmitter being configured: the one in hand, or else the worn one. */
        private TransmitterLook look() {
            var player = Minecraft.getInstance().player;
            if (player != null) {
                for (ItemStack stack : new ItemStack[]{player.getMainHandItem(), player.getOffhandItem(), Transmitters.worn(player)}) {
                    TransmitterLook look = TransmitterLook.of(stack);
                    if (look != null && look.tier() == tier) {
                        return look;
                    }
                }
            }
            return new TransmitterLook(tier, false);
        }
    }
}
