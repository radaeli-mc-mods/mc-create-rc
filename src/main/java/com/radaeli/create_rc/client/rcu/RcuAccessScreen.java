package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.permissions.RcuAccess;
import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.ruilib.ui.Alignment;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Button;
import com.radaeli.ruilib.ui.Column;
import com.radaeli.ruilib.ui.Divider;
import com.radaeli.ruilib.ui.Insets;
import com.radaeli.ruilib.ui.Label;
import com.radaeli.ruilib.ui.Panel;
import com.radaeli.ruilib.ui.RadioGroup;
import com.radaeli.ruilib.ui.Row;
import com.radaeli.ruilib.ui.ScrollView;
import com.radaeli.ruilib.ui.Spacer;
import com.radaeli.ruilib.ui.TextField;
import com.radaeli.ruilib.ui.UiPalette;
import com.radaeli.ruilib.ui.UiScreen;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * RCU permissions screen built exclusively with r-ui-lib, following the Slate &amp; Copper-RF
 * visual direction: crisp dark slate panel, 1px hairline border, 2px left idle/active stripe,
 * instant-apply access mode radio selector, and two-click confirmation for allowlist revocations.
 */
public final class RcuAccessScreen extends UiScreen {
    private static final int PANEL_W = 280;
    private static final int STRIPE_W = 2;
    private static final int PAD_LEFT = 10;
    private static final int PAD_RIGHT = 12;
    private static final int PAD_Y = 10;
    private static final int CONTENT_W = PANEL_W - STRIPE_W - PAD_LEFT - PAD_RIGHT;
    private static final int ADD_BTN_W = 48;
    private static final int REVOKE_BTN_W = 54;
    private static final int REVOKE_ARM_MILLIS = 3_000;

    private static final UiPalette RC_PALETTE = new UiPalette(
            0x55090A0C, // screen backdrop dim (blur stays strictly behind the panel)
            0xF2141619, // panel
            0xFF1A1D22, // card / surface
            0xFF2B3038, // border
            0xFF262B33, // divider
            0xFFECEFF4, // text
            0xFF8A93A2, // mutedText
            0xFFD67B5B, // accent (Copper-RF)
            0xFF20242B, // button
            0xFF292E37, // buttonHover
            0xFF1A1D22, // buttonPressed
            0xFF4A505C, // disabled
            0xFFC87456, // focus (Copper-RF idle)
            0x88000000, // overlay
            0xFF6BE06B, // success (Signal Mint)
            0xFFE4B763, // warning (Caution Amber)
            0xFFE05252  // error (Telemetry Red)
    );

    private static final UiTheme RC_THEME = new UiTheme(RC_PALETTE, UiTheme.DARK.tokens());

    private static final int ACCENT_IDLE = 0xFFC87456;
    private static final int TEXT_PRIMARY = 0xFFE2E6EC;

    private RcuAccessPayloads.Snapshot data;
    @Nullable
    private UUID armedRevoke;
    private long armedUntil;

    private final Panel panel;
    private final Row shellRow;
    private final Column bodyColumn;

    private final Label ownerLabel;
    private final Label shortIdLabel;
    private final Label kindLabel;
    private final Label liveLabel;
    private final Label readOnlyLabel;
    private final Column modeHost;
    private final Label countLabel;
    private final Column inactiveHintHost;
    private final TextField nameField;
    private final Button addButton;
    private final ScrollView allowlistView;
    private final Panel allowlistPanel;
    private final Label feedbackLabel;

    public RcuAccessScreen(RcuAccessPayloads.Snapshot initial) {
        this(initial, new Column(0, Alignment.CENTER, Alignment.CENTER));
    }

    private RcuAccessScreen(RcuAccessPayloads.Snapshot initial, Column rootColumn) {
        super(Component.translatable("screen.create_rc.rcu_access.title"), rootColumn, RC_THEME);
        this.data = initial;

        this.ownerLabel = new Label(Component.empty(), RC_PALETTE.mutedText());
        this.shortIdLabel = new Label(Component.empty(), RC_PALETTE.accent());
        this.kindLabel = new Label(Component.empty(), RC_PALETTE.mutedText());
        this.liveLabel = new Label(Component.empty());
        this.readOnlyLabel = new Label(Component.empty(), RC_PALETTE.warning());
        this.modeHost = new Column(0, Alignment.START, Alignment.STRETCH);
        this.countLabel = new Label(Component.empty(), RC_PALETTE.mutedText());
        this.inactiveHintHost = new Column(0, Alignment.START, Alignment.STRETCH);

        this.nameField = new TextField(Component.translatable("screen.create_rc.rcu_access.player_hint"));
        this.nameField.setMaxLength(16);
        this.nameField.setPreferredSize(CONTENT_W - ADD_BTN_W - 4, 18);

        this.addButton = new Button(Component.translatable("screen.create_rc.rcu_access.add"), this::submitAdd);
        this.addButton.setPreferredSize(ADD_BTN_W, 18);

        this.allowlistView = new ScrollView(2);
        this.allowlistPanel = new Panel(this.allowlistView, Insets.all(4)).setBackground(0xFF0E1013);

        this.feedbackLabel = new Label(Component.empty());

        this.bodyColumn = new Column(4, Alignment.START, Alignment.STRETCH);
        buildBody();

        this.shellRow = new Row(0, Alignment.START, Alignment.STRETCH);
        this.panel = new Panel(this.shellRow, Insets.ZERO);
        rebuildShellStripe();

        rootColumn.add(this.panel);
        syncView(false);
    }

    private void buildBody() {
        bodyColumn.add(Spacer.fixed(1, PAD_Y - 4));

        Row headerTop = new Row(4, Alignment.START, Alignment.CENTER);
        headerTop.add(new Label(Component.translatable("screen.create_rc.rcu_access.title"), RC_PALETTE.text()));
        headerTop.add(Spacer.flex());
        headerTop.add(ownerLabel);
        bodyColumn.add(headerTop);

        Row headerMeta = new Row(0, Alignment.START, Alignment.CENTER);
        headerMeta.add(shortIdLabel);
        headerMeta.add(kindLabel);
        headerMeta.add(Spacer.flex());
        headerMeta.add(liveLabel);
        bodyColumn.add(headerMeta);

        bodyColumn.add(new Divider(Divider.Orientation.HORIZONTAL, 1, null, Insets.symmetric(0, 2)));

        Row modeHeader = new Row(4, Alignment.START, Alignment.CENTER);
        modeHeader.add(new Label(Component.translatable("screen.create_rc.rcu_access.section.mode"), RC_PALETTE.mutedText()));
        modeHeader.add(Spacer.flex());
        modeHeader.add(readOnlyLabel);
        bodyColumn.add(modeHeader);

        bodyColumn.add(modeHost);

        bodyColumn.add(Spacer.fixed(1, 2));
        Row sharedHeader = new Row(4, Alignment.START, Alignment.CENTER);
        sharedHeader.add(new Label(Component.translatable("screen.create_rc.rcu_access.section.shared"), RC_PALETTE.mutedText()));
        sharedHeader.add(Spacer.flex());
        sharedHeader.add(countLabel);
        bodyColumn.add(sharedHeader);

        bodyColumn.add(inactiveHintHost);

        Row addRow = new Row(4, Alignment.START, Alignment.CENTER);
        addRow.add(nameField);
        addRow.add(addButton);
        bodyColumn.add(addRow);

        bodyColumn.add(allowlistPanel);

        bodyColumn.add(new Divider(Divider.Orientation.HORIZONTAL, 1, null, Insets.symmetric(0, 2)));

        Row footer = new Row(4, Alignment.START, Alignment.CENTER);
        // The antenna and other upgrades live in their own container menu (phase 10); the server checks access.
        Button upgrades = new Button(Component.translatable("gui.create_rc.rcu_access.upgrades"),
                () -> PacketDistributor.sendToServer(new RcuAccessPayloads.OpenUpgrades(data.rcuId())));
        upgrades.setPreferredSize(64, 18);
        footer.add(upgrades);
        footer.add(feedbackLabel);
        footer.add(Spacer.flex());
        footer.add(new Label(Component.translatable("screen.create_rc.rcu_access.esc"), RC_PALETTE.mutedText()));
        bodyColumn.add(footer);

        bodyColumn.add(Spacer.fixed(1, PAD_Y - 4));
    }

    private void rebuildShellStripe() {
        for (var child : List.copyOf(shellRow.children())) {
            shellRow.remove(child);
        }
        boolean active = data.activePilots() > 0 || data.activeObservers() > 0;
        int stripeColor = active ? RC_PALETTE.success() : ACCENT_IDLE;
        shellRow.add(new Divider(Divider.Orientation.VERTICAL, STRIPE_W, stripeColor, Insets.ZERO));
        shellRow.add(Spacer.fixed(PAD_LEFT, 1));
        shellRow.add(bodyColumn);
        shellRow.add(Spacer.fixed(PAD_RIGHT, 1));
    }

    public boolean isFor(UUID rcuId) {
        return data.rcuId().equals(rcuId);
    }

    public void update(RcuAccessPayloads.Snapshot updated) {
        boolean clearInput = "command.create_rc.access.allowed_added".equals(updated.feedbackKey()) && !updated.feedbackError();
        this.data = updated;
        if (armedRevoke != null && updated.allowed().stream().noneMatch(p -> p.id().equals(armedRevoke))) {
            armedRevoke = null;
        }
        syncView(clearInput);
        if (width > 0 && height > 0) {
            layoutRoot(theme());
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public Bounds jeiGuiBounds() {
        return panel.bounds();
    }

    @Override
    protected void layoutRoot(UiTheme theme) {
        int listHeight = height > 0
                ? Math.max(58, Math.min(110, height - 220))
                : 90;
        allowlistView.setPreferredSize(CONTENT_W - 8, listHeight);
        super.layoutRoot(theme);
    }

    @Override
    public void tick() {
        super.tick();
        if (armedRevoke != null && Util.getMillis() > armedUntil) {
            armedRevoke = null;
            rebuildAllowlist();
            if (width > 0 && height > 0) {
                layoutRoot(theme());
            }
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                && focusedComponent() == nameField
                && data.canEdit()) {
            submitAdd();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void syncView(boolean clearInput) {
        rebuildShellStripe();

        boolean active = data.activePilots() > 0 || data.activeObservers() > 0;
        ownerLabel.setText(Component.translatable("screen.create_rc.rcu_access.owner", data.ownerName()));
        shortIdLabel.setText(Component.literal("#" + data.shortId()));
        Component kind = Component.translatable(data.isSublevel()
                ? "screen.create_rc.rcu_access.kind.sublevel"
                : "screen.create_rc.rcu_access.kind.static");
        kindLabel.setText(Component.literal(" · ").append(kind));

        liveLabel.setText((active
                ? Component.translatable("screen.create_rc.rcu_access.live", data.activePilots(), data.activeObservers())
                : Component.translatable("screen.create_rc.rcu_access.idle"))
                .withColor(active ? RC_PALETTE.success() : RC_PALETTE.mutedText()));

        readOnlyLabel.setText(data.canEdit()
                ? Component.empty()
                : Component.translatable("screen.create_rc.rcu_access.read_only"));

        rebuildModeGroup();

        countLabel.setText(Component.literal(data.allowed().size() + " / " + RcuAccess.MAX_ALLOWED_PLAYERS));

        for (var child : List.copyOf(inactiveHintHost.children())) {
            inactiveHintHost.remove(child);
        }
        if (data.modeOrdinal() != AccessMode.SHARED.ordinal()) {
            inactiveHintHost.add(new Label(
                    Component.translatable("screen.create_rc.rcu_access.shared_inactive"),
                    RC_PALETTE.mutedText()));
        }

        if (clearInput) {
            nameField.setValue("");
        }
        nameField.setEnabled(data.canEdit());
        addButton.setEnabled(data.canEdit());

        rebuildAllowlist();

        int feedbackColor = data.feedbackKey().isEmpty()
                ? RC_PALETTE.mutedText()
                : data.feedbackError() ? RC_PALETTE.error() : RC_PALETTE.success();
        feedbackLabel.setText(feedbackComponent().withColor(feedbackColor));
    }

    private void rebuildModeGroup() {
        for (var child : List.copyOf(modeHost.children())) {
            modeHost.remove(child);
        }
        AccessMode[] modes = AccessMode.values();
        AccessMode current = modes[Math.max(0, Math.min(modes.length - 1, data.modeOrdinal()))];
        List<RadioGroup.Option<AccessMode>> options = new ArrayList<>(modes.length);
        for (AccessMode mode : modes) {
            String key = mode.name().toLowerCase();
            options.add(new RadioGroup.Option<>(
                    mode,
                    Component.translatable("access.create_rc.mode." + key),
                    Component.translatable("screen.create_rc.rcu_access.mode_hint." + key),
                    data.canEdit()));
        }
        RadioGroup<AccessMode> group = new RadioGroup<>(options, current, 2, selected -> {
            if (!data.canEdit() || selected == null) {
                return;
            }
            armedRevoke = null;
            PacketDistributor.sendToServer(new RcuAccessPayloads.SetMode(data.rcuId(), selected.ordinal()));
        });
        modeHost.add(group);
    }

    private void rebuildAllowlist() {
        for (var child : List.copyOf(allowlistView.children())) {
            allowlistView.remove(child);
        }
        List<RcuAccessPayloads.AllowedPlayer> allowed = data.allowed();
        if (allowed.isEmpty()) {
            allowlistView.add(new Label(
                    Component.translatable("screen.create_rc.rcu_access.empty"),
                    RC_PALETTE.mutedText()));
            return;
        }
        for (RcuAccessPayloads.AllowedPlayer entry : allowed) {
            Row row = new Row(6, Alignment.START, Alignment.CENTER);

            Divider dot = new Divider(
                    Divider.Orientation.VERTICAL,
                    4,
                    entry.active() ? RC_PALETTE.success() : RC_PALETTE.border(),
                    Insets.ZERO);
            dot.setPreferredSize(4, 4);
            row.add(dot);

            row.add(new Label(Component.literal(entry.name()), TEXT_PRIMARY));
            row.add(Spacer.flex());

            boolean armed = entry.id().equals(armedRevoke);
            Component btnLabel = Component.translatable(armed
                    ? "screen.create_rc.rcu_access.confirm"
                    : "screen.create_rc.rcu_access.revoke");
            Button revokeBtn = new Button(btnLabel, () -> handleRevokeClick(entry));
            revokeBtn.setPreferredSize(REVOKE_BTN_W, 16);
            revokeBtn.setEnabled(data.canEdit());
            row.add(revokeBtn);

            allowlistView.add(row);
        }
    }

    private void handleRevokeClick(RcuAccessPayloads.AllowedPlayer entry) {
        if (!data.canEdit()) {
            return;
        }
        if (entry.id().equals(armedRevoke)) {
            armedRevoke = null;
            PacketDistributor.sendToServer(new RcuAccessPayloads.RevokeAllowed(data.rcuId(), entry.id()));
        } else {
            armedRevoke = entry.id();
            armedUntil = Util.getMillis() + REVOKE_ARM_MILLIS;
            rebuildAllowlist();
            if (width > 0 && height > 0) {
                layoutRoot(theme());
            }
        }
    }

    private net.minecraft.network.chat.MutableComponent feedbackComponent() {
        if (data.feedbackKey().isEmpty()) {
            return Component.translatable("screen.create_rc.rcu_access.instant_hint");
        }
        if ("command.create_rc.access.mode_set".equals(data.feedbackKey())) {
            return Component.translatable(
                    data.feedbackKey(),
                    Component.translatable("access.create_rc.mode." + data.feedbackArg()));
        }
        return data.feedbackArg().isEmpty()
                ? Component.translatable(data.feedbackKey())
                : Component.translatable(data.feedbackKey(), data.feedbackArg());
    }

    private void submitAdd() {
        String name = nameField.value().trim();
        if (!name.isEmpty()) {
            armedRevoke = null;
            PacketDistributor.sendToServer(new RcuAccessPayloads.AddAllowed(data.rcuId(), name));
        }
    }
}
