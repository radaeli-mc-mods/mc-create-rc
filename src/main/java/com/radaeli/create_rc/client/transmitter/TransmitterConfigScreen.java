package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
import com.radaeli.create_rc.transmitter.TransmitterRig;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.bindings.AxisBinding;
import com.radaeli.create_rc.transmitter.bindings.ButtonBinding;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.AxisDriver;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.control.Travel;
import com.radaeli.create_rc.transmitter.menu.TransmitterConfigMenu;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Organises a transmitter's commands (phases 11 and 12): one row per control, with its key and its two frequency
 * items, like the Linked Controller's ghost slots. Every change is a request to the server, which edits the item
 * and syncs it back; the screen only ever draws the stack as it is.
 *
 * <ul>
 *     <li>Click a frequency box with an item on the cursor to set it, with an empty cursor (or right-click) to clear
 *     it.</li>
 *     <li>Click the key box, then press a key or a mouse button; Backspace unbinds, Esc cancels.</li>
 *     <li>Drag a row by its name onto another to swap them (a button's pair can go to an axis direction and back);
 *     right-click a name to clear the row; the small T makes a button a toggle.</li>
 *     <li>The import slot copies a Linked Controller, a Tweaked Controller or a Linked Typewriter put in it; Discover
 *     fills free buttons from the receivers of the bound vehicle; Learn closes the screen and binds by pointing at a
 *     Redstone Link.</li>
 * </ul>
 *
 * <p>The right panel shows the transmitter itself, turning slowly, with the control under the mouse pressed and lit,
 * and below it the settings of the selected axis.
 */
public final class TransmitterConfigScreen extends AbstractContainerScreen<TransmitterConfigMenu> {
    private static final int W = 256;
    private static final int H = 256;
    private static final int LIST_X = 8;
    private static final int LIST_Y = 46;
    private static final int LIST_W = 172;
    private static final int LIST_BOTTOM = 160;
    private static final int ROW_H = 19;
    private static final int PANEL_X = 186;
    private static final int PANEL_W = 62;
    private static final int MODEL_Y = 30;
    private static final int MODEL_H = 50;

    private static final int NAME_W = 64;
    private static final int KEY_X = NAME_W + 2;
    private static final int KEY_W = 44;
    private static final int FREQ_X = KEY_X + KEY_W + 4;
    private static final int TOGGLE_X = FREQ_X + 40;

    private static final int PANEL = 0xFF2B2B2B;
    private static final int PANEL_LIGHT = 0xFF3B3B3C;
    private static final int RIM = 0xFF9A5038;
    private static final int RIM_LIGHT = 0xFFC87456;
    private static final int WELL = 0xFF171B23;
    private static final int ROW = 0xFF20232A;
    private static final int ROW_HOVER = 0xFF282C37;
    private static final int EDGE_DARK = 0xFF13161D;
    private static final int EDGE_LIGHT = 0xFF464C5F;
    private static final int TEXT = 0xFFF4EDE2;
    private static final int MUTED = 0xFFB5A796;
    private static final int COPPER = 0xFFE0895A;
    private static final int COBALT = 0xFF5371C6;
    private static final int AMBER = 0xFFE4B763;
    private static final int RED = 0xFFE05252;
    private static final int GREEN = 0xFF6BE06B;

    private enum Tab { BUTTONS, KEYPAD, AXES }

    private Tab tab = Tab.BUTTONS;
    private int scroll;
    /** The slot whose key is being captured, or null. */
    @Nullable
    private String capturing;
    /** The row dragged by its name, or null. */
    @Nullable
    private String dragging;
    /** The axis whose settings the panel shows. */
    @Nullable
    private String selectedAxis;
    /** The control under the mouse, for the model in the panel. */
    @Nullable
    private ControlLayout.Slot hovered;
    @Nullable
    private Component report;
    private List<Component> reportDetails = List.of();
    private long reportAt;

    public TransmitterConfigScreen(TransmitterConfigMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = W;
        imageHeight = H;
        inventoryLabelX = TransmitterConfigMenu.INVENTORY_X;
        inventoryLabelY = TransmitterConfigMenu.INVENTORY_Y - 11;
        titleLabelX = 30;
        titleLabelY = 6;
    }

    public static void register(RegisterMenuScreensEvent event) {
        event.register(ModContent.TRANSMITTER_CONFIG_MENU.get(), TransmitterConfigScreen::new);
    }

    @Override
    protected void init() {
        super.init();
        TransmitterReports.listen(this::onReport);
    }

    @Override
    public void removed() {
        TransmitterReports.listen(null);
        TransmitterReports.clear();
        super.removed();
    }

    private void onReport(Object payload) {
        reportAt = Util.getMillis();
        if (payload instanceof ConfigPayloads.ImportReport importReport) {
            int left = importReport.leftOut().size();
            report = left == 0
                    ? Component.translatable("gui.create_rc.transmitter.imported", importReport.imported())
                    : Component.translatable("gui.create_rc.transmitter.imported_left", importReport.imported(), left);
            List<Component> details = new ArrayList<>();
            if (left > 0) {
                details.add(Component.translatable("gui.create_rc.transmitter.left_out").withColor(AMBER));
                for (ConfigPayloads.LeftOut out : importReport.leftOut()) {
                    MutableComponent line = Component.literal("· " + out.source());
                    if (!out.key().isNone()) {
                        line.append(" [").append(keyName(out.key())).append("]");
                    }
                    details.add(line.withColor(MUTED));
                }
            }
            reportDetails = details;
        } else if (payload instanceof ConfigPayloads.DiscoveryResult discovery) {
            report = Component.translatable("gui.create_rc.transmitter.discovered", discovery.added(), discovery.found());
            List<Component> details = new ArrayList<>();
            details.add(Component.translatable("gui.create_rc.transmitter.discovery_detail", discovery.found(),
                    discovery.added(), discovery.alreadyBound(), discovery.notFit()).withColor(MUTED));
            reportDetails = details;
        }
    }

    /* Data. */

    private ControlLayout layout() {
        return menu.layout();
    }

    private TransmitterBindings bindings() {
        return TransmitterBindings.of(menu.stack());
    }

    private List<ControlLayout.Slot> rows() {
        List<ControlLayout.Slot> rows = new ArrayList<>();
        for (ControlLayout.Slot slot : layout().slots()) {
            boolean keypad = slot.kind() == ControlLayout.SlotKind.BUTTON && layout().button(slot.id()).keypad();
            boolean show = switch (tab) {
                case BUTTONS -> slot.kind() == ControlLayout.SlotKind.BUTTON && !keypad;
                case KEYPAD -> keypad;
                case AXES -> slot.isAxis();
            };
            if (show) {
                rows.add(slot);
            }
        }
        return rows;
    }

    private List<Tab> tabs() {
        List<Tab> tabs = new ArrayList<>(List.of(Tab.BUTTONS));
        if (layout().buttonCount() > layout().bodyButtonCount()) {
            tabs.add(Tab.KEYPAD);
        }
        tabs.add(Tab.AXES);
        return tabs;
    }

    private int maxScroll() {
        int visible = (LIST_BOTTOM - LIST_Y) / ROW_H;
        return Math.max(0, rows().size() - visible);
    }

    private static Component slotName(ControlLayout.Slot slot) {
        return Component.translatable("transmitter.create_rc.slot." + slot.ref());
    }

    private static Component keyName(KeyRef key) {
        if (key == null || key.isNone()) {
            return Component.translatable("gui.create_rc.transmitter.no_key");
        }
        InputConstants.Type type = InputConstants.Type.values()[Mth.clamp(key.type(), 0, 2)];
        return type.getOrCreate(key.code()).getDisplayName();
    }

    private void send(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    /* Drawing. */

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        hovered = null;
        super.render(graphics, mouseX, mouseY, partialTick);
        if (dragging != null) {
            Component name = layout().slot(dragging).map(TransmitterConfigScreen::slotName).orElse(Component.empty());
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 400);
            int w = font.width(name) + 6;
            graphics.fill(mouseX + 4, mouseY - 2, mouseX + 4 + w, mouseY + 10, 0xE0171B23);
            graphics.drawString(font, name, mouseX + 7, mouseY, COPPER, false);
            graphics.pose().popPose();
        }
        tooltips(graphics, mouseX, mouseY);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + W, y + H, RIM);
        graphics.fill(x + 1, y + 1, x + W, y + 2, RIM_LIGHT);
        graphics.fill(x + 1, y + 1, x + 2, y + H, RIM_LIGHT);
        graphics.fill(x + 2, y + 2, x + W - 2, y + H - 2, PANEL);
        graphics.fill(x + 2, y + 2, x + W - 2, y + 28, PANEL_LIGHT);
        for (Slot slot : menu.slots) {
            slotFrame(graphics, x + slot.x, y + slot.y);
        }
        if (menu.getSlot(TransmitterConfigMenu.IMPORT_SLOT).getItem().isEmpty()) {
            graphics.drawString(font, "+", x + TransmitterConfigMenu.IMPORT_X + 5, y + TransmitterConfigMenu.IMPORT_Y + 4,
                    0x60B5A796, false);
        }
        drawTopButtons(graphics, mouseX, mouseY);
        drawTabs(graphics, mouseX, mouseY);
        drawList(graphics, mouseX, mouseY);
        drawPanel(graphics, mouseX, mouseY);
    }

    private void slotFrame(GuiGraphics graphics, int sx, int sy) {
        graphics.fill(sx - 1, sy - 1, sx + 17, sy + 17, EDGE_DARK);
        graphics.fill(sx, sy, sx + 17, sy + 17, EDGE_LIGHT);
        graphics.fill(sx, sy, sx + 16, sy + 16, WELL);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, TEXT, false);
        Component tier = Component.translatable("gui.create_rc.transmitter.tier." + menu.tier().name().toLowerCase(Locale.ROOT));
        graphics.drawString(font, tier, titleLabelX, titleLabelY + 10, COPPER, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
        if (report != null && Util.getMillis() - reportAt < 20_000L) {
            graphics.drawString(font, report, LIST_X, LIST_BOTTOM + 3, reportDetails.size() > 1 ? AMBER : GREEN, false);
        } else if (capturing != null) {
            graphics.drawString(font, Component.translatable("gui.create_rc.transmitter.press_key"), LIST_X,
                    LIST_BOTTOM + 3, AMBER, false);
        }
    }

    /* Top bar: Discover and Learn. */

    private static final int BUTTON_Y = 8;
    private static final int DISCOVER_X = 140;
    private static final int LEARN_X = 196;
    private static final int TOP_BUTTON_W = 52;

    private void drawTopButtons(GuiGraphics graphics, int mouseX, int mouseY) {
        button(graphics, DISCOVER_X, BUTTON_Y, TOP_BUTTON_W, Component.translatable("gui.create_rc.transmitter.discover"),
                mouseX, mouseY, COBALT);
        button(graphics, LEARN_X, BUTTON_Y, TOP_BUTTON_W, Component.translatable("gui.create_rc.transmitter.learn"),
                mouseX, mouseY, COPPER);
    }

    private void button(GuiGraphics graphics, int bx, int by, int bw, Component label, int mouseX, int mouseY, int accent) {
        int x = leftPos + bx;
        int y = topPos + by;
        boolean hover = inside(mouseX, mouseY, x, y, bw, 14);
        graphics.fill(x, y, x + bw, y + 14, EDGE_DARK);
        graphics.fill(x + 1, y + 1, x + bw - 1, y + 13, hover ? ROW_HOVER : ROW);
        graphics.fill(x + 1, y + 12, x + bw - 1, y + 13, accent);
        graphics.drawString(font, label, x + (bw - font.width(label)) / 2, y + 3, hover ? TEXT : MUTED, false);
    }

    /* Tabs. */

    private static final int TAB_Y = 31;
    private static final int TAB_W = 56;

    private void drawTabs(GuiGraphics graphics, int mouseX, int mouseY) {
        List<Tab> tabs = tabs();
        for (int i = 0; i < tabs.size(); i++) {
            Tab each = tabs.get(i);
            int x = leftPos + LIST_X + i * (TAB_W + 2);
            int y = topPos + TAB_Y;
            boolean active = each == tab;
            graphics.fill(x, y, x + TAB_W, y + 13, active ? WELL : EDGE_DARK);
            if (active) {
                graphics.fill(x, y, x + TAB_W, y + 1, COPPER);
            }
            Component label = Component.translatable("gui.create_rc.transmitter.tab." + each.name().toLowerCase(Locale.ROOT));
            boolean hover = inside(mouseX, mouseY, x, y, TAB_W, 13);
            graphics.drawString(font, label, x + (TAB_W - font.width(label)) / 2, y + 3,
                    active ? TEXT : hover ? COPPER : MUTED, false);
        }
    }

    /* The list. */

    private void drawList(GuiGraphics graphics, int mouseX, int mouseY) {
        int x0 = leftPos + LIST_X;
        int y0 = topPos + LIST_Y;
        graphics.fill(x0 - 2, y0 - 2, x0 + LIST_W + 2, topPos + LIST_BOTTOM + 1, WELL);
        scroll = Mth.clamp(scroll, 0, maxScroll());
        List<ControlLayout.Slot> rows = rows();
        TransmitterBindings bindings = bindings();
        ControlLayout layout = layout();
        graphics.enableScissor(x0 - 2, y0 - 2, x0 + LIST_W + 2, topPos + LIST_BOTTOM + 1);
        for (int i = scroll; i < rows.size(); i++) {
            int y = y0 + (i - scroll) * ROW_H;
            if (y + ROW_H > topPos + LIST_BOTTOM + ROW_H) {
                break;
            }
            ControlLayout.Slot slot = rows.get(i);
            boolean hover = inside(mouseX, mouseY, x0, y, LIST_W, ROW_H - 1) && mouseY < topPos + LIST_BOTTOM;
            if (hover) {
                hovered = slot;
            }
            boolean selected = slot.isAxis() && slot.id().equals(selectedAxis);
            graphics.fill(x0, y, x0 + LIST_W, y + ROW_H - 1, hover || selected ? ROW_HOVER : ROW);
            if (selected) {
                graphics.fill(x0, y, x0 + 1, y + ROW_H - 1, COPPER);
            }
            // Name, live: lit while the control is held on the worn transmitter.
            boolean live = livePress(slot) > 0.5F;
            Component name = slotName(slot);
            String shown = font.plainSubstrByWidth(name.getString(), NAME_W - 6);
            graphics.drawString(font, shown, x0 + 4, y + 5, live ? RED : dragging != null && hover ? COPPER : TEXT, false);
            // Key box.
            KeyRef key = bindings.key(layout, slot);
            boolean capture = slot.ref().equals(capturing);
            int kx = x0 + KEY_X;
            boolean keyHover = inside(mouseX, mouseY, kx, y + 2, KEY_W, 14);
            graphics.fill(kx, y + 2, kx + KEY_W, y + 16, capture ? AMBER : keyHover ? EDGE_LIGHT : EDGE_DARK);
            graphics.fill(kx + 1, y + 3, kx + KEY_W - 1, y + 15, WELL);
            Component keyText = capture ? Component.literal(Util.getMillis() / 300 % 2 == 0 ? "> _ <" : ">   <")
                    : keyName(key);
            String keyShown = font.plainSubstrByWidth(keyText.getString(), KEY_W - 4);
            graphics.drawString(font, keyShown, kx + (KEY_W - font.width(keyShown)) / 2, y + 6,
                    capture ? AMBER : key == null || key.isNone() ? 0xFF6A6460 : COBALT, false);
            // Frequency boxes.
            FrequencyPair pair = bindings.pair(layout, slot);
            for (int part = 0; part < 2; part++) {
                int fx = x0 + FREQ_X + part * 19;
                boolean freqHover = inside(mouseX, mouseY, fx, y + 1, 17, 17);
                graphics.fill(fx, y + 1, fx + 17, y + 18, freqHover ? EDGE_LIGHT : EDGE_DARK);
                graphics.fill(fx + 1, y + 2, fx + 16, y + 17, WELL);
                ItemStack stack = pair.part(part);
                if (!stack.isEmpty()) {
                    graphics.renderItem(stack, fx + 1, y + 1);
                }
            }
            // Toggle, for buttons.
            if (slot.kind() == ControlLayout.SlotKind.BUTTON) {
                ButtonBinding button = bindings.button(layout, slot.id());
                int tx = x0 + TOGGLE_X;
                boolean on = button.toggle();
                graphics.fill(tx, y + 5, tx + 9, y + 14, on ? COPPER : EDGE_DARK);
                graphics.drawString(font, "T", tx + 2, y + 6, on ? WELL : MUTED, false);
            }
        }
        graphics.disableScissor();
        // Scroll bar.
        int max = maxScroll();
        if (max > 0) {
            int track = LIST_BOTTOM - LIST_Y;
            int knob = Math.max(10, track * 6 / (rows.size()));
            int ky = y0 + (track - knob) * scroll / max;
            graphics.fill(x0 + LIST_W - 2, ky, x0 + LIST_W, ky + knob, EDGE_LIGHT);
        }
    }

    /** How far the control of {@code slot} is held right now on the transmitter (when it is the worn one). */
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

    /* The panel: the transmitter, and the selected axis. */

    private void drawPanel(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = leftPos + PANEL_X;
        int y = topPos + MODEL_Y;
        graphics.fill(x, y, x + PANEL_W, topPos + LIST_BOTTOM + 1, WELL);
        drawModel(graphics, x + PANEL_W / 2F, y + MODEL_H / 2F + 4F);
        drawAxisSettings(graphics, x + 3, y + MODEL_H + 4, mouseX, mouseY);
    }

    private void drawModel(GuiGraphics graphics, float cx, float cy) {
        TransmitterTier tier = menu.tier();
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
        boolean keypadShown = tab == Tab.KEYPAD;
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
        float keypad = tier.shape().hasKeypad() && keypadShown ? 1F : 0F;
        TransmitterMotion.Frame frame = new TransmitterMotion.Frame(1F, 0F, 0F, 0F, 0F, 0F, keypad, 1F, 1F, 1F, 1F,
                0F, 0F, 0F, 0F, 0F, 1F, 0F);
        float scale = keypad > 0F ? 26F : 40F;
        PoseStack matrices = graphics.pose();
        matrices.pushPose();
        matrices.translate(cx, cy, 150F);
        matrices.scale(scale, -scale, scale);
        matrices.mulPose(Axis.XP.rotationDegrees(50F));
        matrices.mulPose(Axis.YP.rotationDegrees((float) Math.sin(Util.getMillis() / 1800.0) * 18F));
        Lighting.setupFor3DItems();
        TransmitterRenderer.draw(matrices, graphics.bufferSource(), LightTexture.FULL_BRIGHT, tier, true,
                new TransmitterRig.Placement(0F, 0F, 0F, 0F, 0F, 0F), 1F, 1F, frame, sticks, pose);
        graphics.flush();
        matrices.popPose();
        Lighting.setupForFlatItems();
    }

    private static final int SETTING_H = 12;

    private void drawAxisSettings(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        if (tab != Tab.AXES || selectedAxis == null) {
            if (tab == Tab.AXES) {
                for (var line : font.split(Component.translatable("gui.create_rc.transmitter.pick_axis"), PANEL_W - 6)) {
                    graphics.drawString(font, line, x, y, MUTED, false);
                    y += 10;
                }
            }
            return;
        }
        AxisBinding axis = bindings().axis(layout(), selectedAxis);
        graphics.drawString(font, font.plainSubstrByWidth(
                Component.translatable("transmitter.create_rc.input." + selectedAxis).getString(), PANEL_W - 6), x, y, COPPER, false);
        y += SETTING_H;
        settingRow(graphics, x, y, "source", sourceName(axis.source()), mouseX, mouseY);
        settingRow(graphics, x, y + SETTING_H, "travel",
                Component.translatable("gui.create_rc.transmitter.travel." + axis.travel().name().toLowerCase(Locale.ROOT)),
                mouseX, mouseY);
        settingRow(graphics, x, y + SETTING_H * 2, "sensitivity", Component.literal(String.valueOf(axis.sensitivity())),
                mouseX, mouseY);
        settingRow(graphics, x, y + SETTING_H * 3, "dead_zone", Component.literal(String.valueOf(axis.deadZone())),
                mouseX, mouseY);
        settingRow(graphics, x, y + SETTING_H * 4, "spring", Component.translatable(axis.springBack()
                ? "gui.create_rc.transmitter.on" : "gui.create_rc.transmitter.off"), mouseX, mouseY);
        settingRow(graphics, x, y + SETTING_H * 5, "spring_delay",
                Component.literal(axis.springDelayMs() + "ms"), mouseX, mouseY);
    }

    private Component sourceName(AxisSource source) {
        return switch (source.kind()) {
            case KEYS -> Component.translatable("gui.create_rc.transmitter.source.keys");
            case MOUSE_X -> Component.translatable("gui.create_rc.transmitter.source.mouse_x");
            case MOUSE_Y -> Component.translatable("gui.create_rc.transmitter.source.mouse_y");
            case GAMEPAD_AXIS -> Component.translatable("gui.create_rc.transmitter.source.gamepad", source.gamepadAxis() + 1);
        };
    }

    /** One setting: its short label, then the value between a "<" and a ">" to step it. */
    private void settingRow(GuiGraphics graphics, int x, int y, String key, Component value, int mouseX, int mouseY) {
        Component label = Component.translatable("gui.create_rc.transmitter.setting." + key);
        graphics.drawString(font, font.plainSubstrByWidth(label.getString(), 22), x, y, MUTED, false);
        int vx = x + 24;
        boolean leftHover = inside(mouseX, mouseY, vx, y - 1, 7, 10);
        boolean rightHover = inside(mouseX, mouseY, vx + PANEL_W - 33, y - 1, 7, 10);
        graphics.drawString(font, "<", vx, y, leftHover ? COPPER : EDGE_LIGHT, false);
        graphics.drawString(font, ">", vx + PANEL_W - 33, y, rightHover ? COPPER : EDGE_LIGHT, false);
        String shown = font.plainSubstrByWidth(value.getString(), PANEL_W - 42);
        graphics.drawString(font, shown, vx + (PANEL_W - 26 - font.width(shown)) / 2, y, TEXT, false);
    }

    private void tooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        if (report != null && !reportDetails.isEmpty() && inside(mouseX, mouseY, leftPos + LIST_X, topPos + LIST_BOTTOM + 2,
                LIST_W, 10)) {
            graphics.renderComponentTooltip(font, reportDetails, mouseX, mouseY);
            return;
        }
        if (inside(mouseX, mouseY, leftPos + DISCOVER_X, topPos + BUTTON_Y, TOP_BUTTON_W, 14)) {
            graphics.renderTooltip(font, font.split(Component.translatable("gui.create_rc.transmitter.discover.hint"), 180),
                    mouseX, mouseY);
        } else if (inside(mouseX, mouseY, leftPos + LEARN_X, topPos + BUTTON_Y, TOP_BUTTON_W, 14)) {
            graphics.renderTooltip(font, font.split(Component.translatable("gui.create_rc.transmitter.learn.hint"), 180),
                    mouseX, mouseY);
        } else if (inside(mouseX, mouseY, leftPos + TransmitterConfigMenu.IMPORT_X, topPos + TransmitterConfigMenu.IMPORT_Y, 16, 16)
                && menu.getSlot(TransmitterConfigMenu.IMPORT_SLOT).getItem().isEmpty()) {
            graphics.renderTooltip(font, font.split(Component.translatable("gui.create_rc.transmitter.import.hint"), 180),
                    mouseX, mouseY);
        }
    }

    /* Input. */

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int mx = (int) mouseX;
        int my = (int) mouseY;
        if (capturing != null) {
            // A mouse button while capturing binds that button, unless it is a click on another key box.
            if (!(button == 0 && keyBoxAt(mx, my) != null)) {
                send(new ConfigPayloads.SetKey(menu.containerId, capturing, KeyRef.mouse(button)));
                capturing = null;
                return true;
            }
        }
        if (button == 0 && inside(mx, my, leftPos + DISCOVER_X, topPos + BUTTON_Y, TOP_BUTTON_W, 14)) {
            send(new ConfigPayloads.Discover(menu.containerId));
            playClick();
            return true;
        }
        if (button == 0 && inside(mx, my, leftPos + LEARN_X, topPos + BUTTON_Y, TOP_BUTTON_W, 14)) {
            playClick();
            onClose();
            TransmitterLearnMode.begin();
            return true;
        }
        List<Tab> tabs = tabs();
        for (int i = 0; i < tabs.size(); i++) {
            if (button == 0 && inside(mx, my, leftPos + LIST_X + i * (TAB_W + 2), topPos + TAB_Y, TAB_W, 13)) {
                tab = tabs.get(i);
                scroll = 0;
                playClick();
                return true;
            }
        }
        if (tab == Tab.AXES && selectedAxis != null && settingClick(mx, my)) {
            return true;
        }
        ControlLayout.Slot slot = rowAt(mx, my);
        if (slot != null) {
            int rx = mx - (leftPos + LIST_X);
            if (rx >= KEY_X && rx < KEY_X + KEY_W) {
                capturing = slot.ref();
                return true;
            }
            for (int part = 0; part < 2; part++) {
                int fx = FREQ_X + part * 19;
                if (rx >= fx && rx < fx + 17) {
                    boolean clear = button == 1 || menu.getCarried().isEmpty();
                    send(new ConfigPayloads.SetFrequency(menu.containerId, slot.ref(), part, clear));
                    return true;
                }
            }
            if (slot.kind() == ControlLayout.SlotKind.BUTTON && rx >= TOGGLE_X && rx < TOGGLE_X + 9) {
                send(new ConfigPayloads.ToggleButton(menu.containerId, slot.ref()));
                playClick();
                return true;
            }
            if (rx < NAME_W) {
                if (button == 1) {
                    send(new ConfigPayloads.Clear(menu.containerId, slot.ref()));
                    return true;
                }
                if (slot.isAxis()) {
                    selectedAxis = slot.id();
                }
                dragging = slot.ref();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging != null) {
            ControlLayout.Slot target = rowAt((int) mouseX, (int) mouseY);
            if (target != null && !target.ref().equals(dragging)) {
                send(new ConfigPayloads.Swap(menu.containerId, dragging, target.ref()));
                playClick();
            }
            dragging = null;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inside((int) mouseX, (int) mouseY, leftPos + LIST_X, topPos + LIST_Y, LIST_W, LIST_BOTTOM - LIST_Y)) {
            scroll = Mth.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (capturing != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                capturing = null;
            } else if (keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE) {
                send(new ConfigPayloads.SetKey(menu.containerId, capturing, KeyRef.NONE));
                capturing = null;
            } else {
                send(new ConfigPayloads.SetKey(menu.containerId, capturing, KeyRef.key(keyCode)));
                capturing = null;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /** Steps the selected axis's settings with the arrows of the panel. */
    private boolean settingClick(int mx, int my) {
        int x = leftPos + PANEL_X + 3 + 24;
        int y0 = topPos + MODEL_Y + MODEL_H + 4 + SETTING_H;
        for (int row = 0; row < 6; row++) {
            int y = y0 + row * SETTING_H;
            int step = inside(mx, my, x, y - 1, 7, 10) ? -1 : inside(mx, my, x + PANEL_W - 33, y - 1, 7, 10) ? 1 : 0;
            if (step == 0) {
                continue;
            }
            AxisBinding axis = bindings().axis(layout(), selectedAxis);
            AxisSource source = axis.source();
            Travel travel = axis.travel();
            int sensitivity = axis.sensitivity();
            int deadZone = axis.deadZone();
            boolean spring = axis.springBack();
            int delay = axis.springDelayMs();
            switch (row) {
                case 0 -> source = stepSource(source, step);
                case 1 -> travel = Travel.values()[Math.floorMod(travel.ordinal() + step, Travel.values().length)];
                case 2 -> sensitivity = Mth.clamp(sensitivity + step, AxisDriver.MIN_SENSITIVITY, AxisDriver.MAX_SENSITIVITY);
                case 3 -> deadZone = Mth.clamp(deadZone + step, 0, AxisDriver.MAX_DEAD_ZONE);
                case 4 -> spring = !spring;
                default -> delay = Mth.clamp(delay + step * 100, 0, AxisDriver.MAX_SPRING_DELAY_MS);
            }
            send(new ConfigPayloads.SetAxis(menu.containerId, selectedAxis, source.kind().ordinal(), source.gamepadAxis(),
                    travel.ordinal(), sensitivity, deadZone, spring, delay));
            playClick();
            return true;
        }
        return false;
    }

    /** Keys, mouse x, mouse y, then each gamepad axis, round. */
    private static AxisSource stepSource(AxisSource source, int step) {
        int count = 3 + AxisSource.GAMEPAD_AXES;
        int index = switch (source.kind()) {
            case KEYS -> 0;
            case MOUSE_X -> 1;
            case MOUSE_Y -> 2;
            case GAMEPAD_AXIS -> 3 + source.gamepadAxis();
        };
        int next = Math.floorMod(index + step, count);
        return next < 3 ? AxisSource.of(next, 0) : AxisSource.of(AxisSource.Kind.GAMEPAD_AXIS.ordinal(), next - 3);
    }

    @Nullable
    private ControlLayout.Slot rowAt(int mx, int my) {
        int x0 = leftPos + LIST_X;
        int y0 = topPos + LIST_Y;
        if (mx < x0 || mx >= x0 + LIST_W || my < y0 || my >= topPos + LIST_BOTTOM) {
            return null;
        }
        int index = scroll + (my - y0) / ROW_H;
        List<ControlLayout.Slot> rows = rows();
        return index >= 0 && index < rows.size() ? rows.get(index) : null;
    }

    @Nullable
    private ControlLayout.Slot keyBoxAt(int mx, int my) {
        ControlLayout.Slot slot = rowAt(mx, my);
        int rx = mx - (leftPos + LIST_X);
        return slot != null && rx >= KEY_X && rx < KEY_X + KEY_W ? slot : null;
    }

    private static boolean inside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void playClick() {
        if (minecraft != null) {
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                    net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1F));
        }
    }
}
