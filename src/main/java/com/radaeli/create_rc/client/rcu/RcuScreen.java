package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.client.ui.RcPanel;
import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.client.ui.TitleField;
import com.radaeli.create_rc.client.ui.TitlePlate;
import com.radaeli.create_rc.permissions.RcuAccess;
import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuMenu;
import com.radaeli.create_rc.rcu.RcuName;
import com.radaeli.create_rc.rcu.RcuScreenLayout;
import com.radaeli.create_rc.rcu.UpgradeImpact;
import com.radaeli.create_rc.rcu.UpgradeType;
import com.radaeli.ruilib.ui.AbsoluteLayout;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Button;
import com.radaeli.ruilib.ui.ButtonVariant;
import com.radaeli.ruilib.ui.ScrollView;
import com.radaeli.ruilib.ui.Stepper;
import com.radaeli.ruilib.ui.SurfaceVariant;
import com.radaeli.ruilib.ui.TextField;
import com.radaeli.ruilib.ui.Toggle;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiContainerScreen;
import com.radaeli.ruilib.ui.UiIcons;
import com.radaeli.ruilib.ui.UiContainer;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.Label;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The RCU's one screen, opened by right-clicking the block: its upgrades in real slots above the player's inventory,
 * each with what it gives, then who may use the RCU and whether it emits redstone. The players of a shared RCU are on
 * a plate to the left, only in that mode. Changes apply as they are made and the server answers with a snapshot;
 * whoever may not configure the RCU reads the same screen with its slots locked.
 */
public final class RcuScreen extends UiContainerScreen<RcuMenu> {
    /** From the most open to the most closed, so stepping towards the wanted mode never passes through a stricter one. */
    private static final List<AccessMode> MODES = List.of(AccessMode.PUBLIC, AccessMode.SHARED, AccessMode.PRIVATE);
    private static final int CONFIRM_MILLIS = 3_000;
    private static final int PLATE_PAD = 6;

    private final AbsoluteLayout root;
    private final AbsoluteLayout body = new AbsoluteLayout();
    private final TitlePlate title;
    private final TitleField name;
    private final UiComponent panel;

    private final AbsoluteLayout plateBody = new AbsoluteLayout();
    private final TitlePlate plateTitle;
    private final UiComponent plate;
    private final TextField nameField;
    private final Button addButton;
    private final ScrollView players = new ScrollView(1).setSurface(SurfaceVariant.PLAIN);

    /** The player whose removal waits for the second click, and until when. */
    @Nullable
    private UUID confirming;
    private long confirmUntil;

    public RcuScreen(RcuMenu menu, Inventory inventory, Component title) {
        this(menu, inventory, title, new AbsoluteLayout());
    }

    private RcuScreen(RcuMenu menu, Inventory inventory, Component title, AbsoluteLayout root) {
        super(menu, inventory, title, root, RcTheme.THEME, RcuScreenLayout.WIDTH, RcuScreenLayout.HEIGHT);
        this.root = root;
        this.title = new TitlePlate(Component.translatable("screen.create_rc.rcu.title"));
        this.name = new TitleField(Component.translatable("screen.create_rc.rcu.title"), RcuName.MAX_LENGTH,
                typed -> send(new RcuAccessPayloads.Rename(data().rcuId(), typed)));
        this.panel = RcPanel.plate(body);
        this.plateTitle = new TitlePlate(Component.translatable("screen.create_rc.rcu.players"));
        this.plate = RcPanel.plate(plateBody);
        this.nameField = new TextField(Component.translatable("screen.create_rc.rcu.players.hint")) {
            @Override
            public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
                if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                    addPlayer();
                    return true;
                }
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
        };
        this.nameField.setMaxLength(16);
        this.addButton = new Button(Component.empty(), this::addPlayer).setIcon(UiIcons.PLUS);
        this.addButton.tooltip(Component.translatable("screen.create_rc.rcu.players.add"));
        rebuild();
    }

    @Override
    public void removed() {
        name.settle();
        super.removed();
    }

    private RcuAccessPayloads.Snapshot data() {
        return menu.snapshot();
    }

    private AccessMode mode() {
        AccessMode[] modes = AccessMode.values();
        return modes[Math.max(0, Math.min(modes.length - 1, data().modeOrdinal()))];
    }

    private boolean hasPlate() {
        return mode() == AccessMode.SHARED;
    }

    public boolean isFor(UUID rcuId) {
        return data().rcuId().equals(rcuId);
    }

    /** The server's answer, or a change someone else made. */
    public void update(RcuAccessPayloads.Snapshot snapshot) {
        menu.setSnapshot(snapshot);
        if ("command.create_rc.access.allowed_added".equals(snapshot.feedbackKey())) {
            nameField.setValue("");
        }
        report(snapshot);
        rebuild();
        place();
    }

    /** Only what the controls do not already show: a refusal, and people the change disconnected. */
    private void report(RcuAccessPayloads.Snapshot snapshot) {
        if (snapshot.feedbackKey().isEmpty()) {
            return;
        }
        Component message = Component.translatable(snapshot.feedbackKey(), snapshot.feedbackArg());
        if (snapshot.feedbackError()) {
            toastHost().error(message);
        } else if (snapshot.feedbackKey().startsWith("screen.create_rc.rcu.disconnected")) {
            toastHost().info(message);
        }
    }

    @Override
    protected void init() {
        super.init();
        place();
    }

    /** Puts the panel where it leaves room for the players plate. */
    private void place() {
        if (width > 0) {
            leftPos = RcuScreenLayout.left(width, hasPlate());
            layoutRoot(theme());
        }
    }

    @Override
    protected void layoutRoot(UiTheme theme) {
        root.layout(font, theme, new Bounds(0, 0, width, height));
        panel.layout(font, theme, panelBounds());
        plate.layout(font, theme, plateBounds());
    }

    private Bounds plateBounds() {
        return new Bounds(leftPos - RcuScreenLayout.PLATE_GAP - RcuScreenLayout.PLATE_WIDTH, topPos,
                RcuScreenLayout.PLATE_WIDTH, RcuScreenLayout.HEIGHT);
    }

    @Override
    public List<Bounds> sideBounds() {
        return hasPlate() ? List.of(plateBounds()) : List.of();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        name.settle();
        if (confirming != null && Util.getMillis() > confirmUntil) {
            confirming = null;
            rebuild();
            place();
        }
    }

    /** Fills both plates from the snapshot; the field the player types in is kept. */
    private void rebuild() {
        clear(root);
        root.addAt(panel, new Bounds(0, 0, RcuScreenLayout.WIDTH, RcuScreenLayout.HEIGHT));
        boolean active = data().activePilots() + data().activeObservers() > 0;
        title.setState(Component.translatable(active ? "screen.create_rc.rcu.in_use" : "screen.create_rc.rcu.idle"),
                active ? RcTheme.GREEN : RcTheme.MUTED);
        Component owner = Component.translatable("screen.create_rc.rcu.owner", data().ownerName());
        Component kind = Component.translatable(data().isSublevel()
                ? "screen.create_rc.rcu.on_vehicle" : "screen.create_rc.rcu.fixed").withColor(RcTheme.MUTED);
        String unitName = data().name();
        boolean canEdit = data().canEdit();
        // Whoever may rename the RCU gets the editable title over the plate's empty one.
        title.setTitle(canEdit ? Component.empty() : unitName.isEmpty()
                ? Component.translatable("screen.create_rc.rcu.title") : Component.literal(unitName));
        List<Component> about = new ArrayList<>(List.of(owner, kind));
        if (active) {
            about.add(Component.translatable("screen.create_rc.rcu.in_use.detail",
                    data().activePilots(), data().activeObservers()).withColor(RcTheme.GREEN));
        }
        title.tooltip(Tooltip.of(about.toArray(Component[]::new)));
        clear(body);
        int plateWidth = RcuScreenLayout.WIDTH - 2;
        body.addAt(title, inPanel(1, 1, plateWidth, TitlePlate.HEIGHT));
        if (canEdit) {
            name.setText(unitName);
            about.add(Component.translatable("screen.create_rc.rcu.rename").withColor(RcTheme.COPPER));
            name.tooltip(Tooltip.of(about.toArray(Component[]::new)));
            body.addAt(name, inPanel(1 + TitlePlate.TITLE_X, 1,
                    title.titleRoom(Minecraft.getInstance().font, plateWidth), TitlePlate.HEIGHT - 1));
        }
        for (UpgradeType type : UpgradeType.values()) {
            upgrade(type);
        }
        RcPanel.rule(body, RcuScreenLayout.PAD - 1, RcuScreenLayout.FIRST_RULE_Y - 1, RcuScreenLayout.CONTENT_WIDTH);
        access();
        output();
        RcPanel.rule(body, RcuScreenLayout.PAD - 1, RcuScreenLayout.SECOND_RULE_Y - 1, RcuScreenLayout.CONTENT_WIDTH);
        if (hasPlate()) {
            root.addAt(plate, new Bounds(0, 0, RcuScreenLayout.PLATE_WIDTH, RcuScreenLayout.HEIGHT));
            players();
        }
    }

    private static void clear(UiContainer container) {
        for (UiComponent child : List.copyOf(container.children())) {
            container.remove(child);
        }
    }

    /** Panel coordinates, as {@link RcuScreenLayout} has them, to the body inside its one-pixel frame. */
    private static Bounds inPanel(int x, int y, int width, int height) {
        return new Bounds(x - 1, y - 1, width, height);
    }

    /** What is in the slot and what it gives, or what the RCU does without it. */
    private void upgrade(UpgradeType type) {
        if (data().upgrades().size() <= type.slot()) {
            return;
        }
        RcuAccessPayloads.UpgradeCard card = data().upgrades().get(type.slot());
        ItemStack installed = card.installed();
        Component name = installed.isEmpty() ? Component.translatable(card.typeKey()) : installed.getHoverName();
        Component value = Component.empty();
        int valueColor = RcTheme.TEXT;
        Component note = Component.empty();
        List<Component> lines = new ArrayList<>();
        lines.add(name);
        for (RcuAccessPayloads.ImpactLine line : card.lines()) {
            Component text = Component.translatable(line.valueKey(), line.args().toArray());
            if (!line.labelKey().isEmpty()) {
                value = text;
                valueColor = color(UpgradeImpact.Emphasis.ofOrdinal(line.emphasis()));
                lines.add(Component.translatable("screen.create_rc.rcu.upgrade.value",
                        Component.translatable(line.labelKey()), text).withColor(RcTheme.MUTED));
            } else {
                if (note.getString().isEmpty()) {
                    note = text;
                }
                lines.add(text.copy().withColor(RcTheme.MUTED));
            }
        }
        if (!data().canEdit()) {
            lines.add(ownerOnly());
        }
        Tooltip tooltip = Tooltip.of(lines.toArray(Component[]::new));
        Font measure = Minecraft.getInstance().font;
        int x = RcuScreenLayout.UPGRADE_TEXT_X;
        int y = RcuScreenLayout.upgradeY(type.slot());
        int room = RcuScreenLayout.WIDTH - RcuScreenLayout.PAD - x;
        int valueWidth = Math.min(room / 2, measure.width(value));
        body.addAt(RcPanel.line(name, installed.isEmpty() ? RcTheme.MUTED : RcTheme.COPPER, tooltip),
                inPanel(x, y, room - valueWidth - (valueWidth > 0 ? 6 : 0), 9));
        if (valueWidth > 0) {
            body.addAt(RcPanel.line(value, valueColor, tooltip), inPanel(x + room - valueWidth, y, valueWidth, 9));
        }
        body.addAt(RcPanel.line(note, RcTheme.MUTED, tooltip), inPanel(x, y + 9, room, 9));
    }

    private static int color(UpgradeImpact.Emphasis emphasis) {
        return switch (emphasis) {
            case NORMAL -> RcTheme.TEXT;
            case POSITIVE -> RcTheme.GREEN;
            case MUTED -> RcTheme.MUTED;
            case WARNING -> RcTheme.AMBER;
        };
    }

    private Component ownerOnly() {
        return Component.translatable("screen.create_rc.rcu.owner_only", data().ownerName()).withColor(RcTheme.AMBER);
    }

    private static Component modeName(AccessMode mode) {
        return Component.translatable("access.create_rc.mode." + mode.name().toLowerCase(Locale.ROOT));
    }

    private static Component modeHint(AccessMode mode) {
        return Component.translatable("screen.create_rc.rcu.access.hint." + mode.name().toLowerCase(Locale.ROOT));
    }

    private void access() {
        Component label = Component.translatable("screen.create_rc.rcu.access");
        Bounds place = inPanel(RcuScreenLayout.PAD, RcuScreenLayout.ACCESS_Y, RcuScreenLayout.CONTENT_WIDTH,
                RcuScreenLayout.ROW_HEIGHT);
        if (!data().canEdit()) {
            body.addAt(RcPanel.value(label, modeName(mode()), RcTheme.TEXT, Tooltip.of(modeHint(mode()), ownerOnly())), place);
            return;
        }
        Stepper<AccessMode> stepper = Stepper.ofOptions(label, MODES, mode(), RcuScreen::modeName, Component.empty(), false,
                picked -> send(new RcuAccessPayloads.SetMode(data().rcuId(), picked.ordinal())));
        stepper.tooltip(modeHint(mode()));
        body.addAt(stepper, place);
    }

    private void output() {
        Component label = Component.translatable("screen.create_rc.rcu.output");
        Component hint = Component.translatable("screen.create_rc.rcu.output.hint");
        Bounds place = inPanel(RcuScreenLayout.PAD, RcuScreenLayout.OUTPUT_Y, RcuScreenLayout.CONTENT_WIDTH,
                RcuScreenLayout.ROW_HEIGHT);
        boolean on = data().redstoneOutput();
        if (!data().canEdit()) {
            body.addAt(RcPanel.value(label, Component.translatable(on ? "screen.create_rc.on" : "screen.create_rc.off"),
                    on ? RcTheme.GREEN : RcTheme.TEXT, Tooltip.of(hint, ownerOnly())), place);
            return;
        }
        Toggle ignored = RcPanel.toggle(body, place, label, on, Tooltip.of(hint),
                enabled -> send(new RcuAccessPayloads.SetRedstoneOutput(data().rcuId(), enabled)));
    }

    /** The list of a shared RCU: add by name, remove with a second click. */
    private void players() {
        boolean canEdit = data().canEdit();
        List<RcuAccessPayloads.AllowedPlayer> allowed = data().allowed();
        clear(plateBody);
        int inner = RcuScreenLayout.PLATE_WIDTH - 2;
        plateTitle.setState(Component.literal(Integer.toString(allowed.size())), RcTheme.MUTED);
        plateTitle.tooltip(Component.translatable("screen.create_rc.rcu.players.count", allowed.size(),
                RcuAccess.MAX_ALLOWED_PLAYERS));
        plateBody.addAt(plateTitle, new Bounds(0, 0, inner, TitlePlate.HEIGHT));
        int y = TitlePlate.HEIGHT + 5;
        if (canEdit) {
            plateBody.addAt(nameField, new Bounds(PLATE_PAD, y, inner - 2 * PLATE_PAD - 19, RcPanel.ROW_H));
            plateBody.addAt(addButton, new Bounds(inner - PLATE_PAD - 16, y, 16, RcPanel.ROW_H));
            y += RcPanel.ROW_H + 5;
        }
        clear(players);
        int listHeight = RcuScreenLayout.HEIGHT - 2 - y - PLATE_PAD;
        plateBody.addAt(players, new Bounds(PLATE_PAD, y, inner - 2 * PLATE_PAD, listHeight));
        if (allowed.isEmpty()) {
            players.add(new Label(Component.translatable("screen.create_rc.rcu.players.empty"),
                    RcTheme.MUTED).setOverflow(UiText.Overflow.WRAP, 4));
        }
        for (RcuAccessPayloads.AllowedPlayer player : allowed) {
            players.add(new PlayerRow(player, canEdit));
        }
    }

    private void addPlayer() {
        String name = nameField.value().trim();
        if (!name.isEmpty()) {
            send(new RcuAccessPayloads.AddAllowed(data().rcuId(), name));
        }
    }

    private void remove(RcuAccessPayloads.AllowedPlayer player) {
        if (player.id().equals(confirming)) {
            confirming = null;
            send(new RcuAccessPayloads.RevokeAllowed(data().rcuId(), player.id()));
            return;
        }
        confirming = player.id();
        confirmUntil = Util.getMillis() + CONFIRM_MILLIS;
        rebuild();
        place();
    }

    private static void send(CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }

    /** A name, green while its player is connected to this RCU, and the button that removes it. */
    private final class PlayerRow extends UiContainer {
        private static final int BUTTON_W = 14;
        private final UiComponent name;
        @Nullable
        private final Button remove;

        PlayerRow(RcuAccessPayloads.AllowedPlayer player, boolean canEdit) {
            boolean armed = player.id().equals(confirming);
            Component text = armed ? Component.translatable("screen.create_rc.rcu.players.confirm")
                    : Component.literal(player.name());
            Tooltip tooltip = player.active()
                    ? Tooltip.of(Component.literal(player.name()), Component.translatable("screen.create_rc.rcu.in_use").withColor(RcTheme.GREEN))
                    : Tooltip.of(Component.literal(player.name()));
            name = add(RcPanel.line(text, armed ? RcTheme.AMBER : player.active() ? RcTheme.GREEN : RcTheme.TEXT, tooltip));
            if (canEdit) {
                remove = add(new Button(Component.empty(), () -> RcuScreen.this.remove(player))
                        .setIcon(armed ? UiIcons.CONFIRM : UiIcons.CLOSE)
                        .setVariant(armed ? ButtonVariant.DANGER : ButtonVariant.GHOST));
                remove.tooltip(Component.translatable(armed ? "screen.create_rc.rcu.players.confirm"
                        : "screen.create_rc.rcu.players.remove", player.name()));
            } else {
                remove = null;
            }
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return new UiSize(maxWidth, BUTTON_W);
        }

        @Override
        protected void layoutChildren(Font font, UiTheme theme) {
            Bounds b = bounds();
            int buttonWidth = remove == null ? 0 : BUTTON_W;
            name.layout(font, theme, new Bounds(b.x(), b.y() + 3, b.width() - buttonWidth - 2, 9));
            if (remove != null) {
                remove.layout(font, theme, new Bounds(b.right() - BUTTON_W, b.y(), BUTTON_W, b.height()));
            }
        }
    }
}
