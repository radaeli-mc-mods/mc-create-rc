package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import com.radaeli.ruilib.ui.Alignment;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Column;
import com.radaeli.ruilib.ui.Divider;
import com.radaeli.ruilib.ui.Insets;
import com.radaeli.ruilib.ui.Label;
import com.radaeli.ruilib.ui.Panel;
import com.radaeli.ruilib.ui.Row;
import com.radaeli.ruilib.ui.Spacer;
import com.radaeli.ruilib.ui.Toggle;
import com.radaeli.ruilib.ui.UiScreen;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.UUID;

/**
 * The RCU's redstone output, a flow screen of the home ({@link RcuHomeScreen}) with the same rules as the access
 * screen: anyone who can open the RCU sees it, only the owner (or an operator) within reach changes it, and the
 * server answers every change with a snapshot. One toggle, applied as it is flipped; off by default.
 */
public final class RcuOutputScreen extends UiScreen implements RcuSnapshotView {
    private static final int PANEL_W = 268;
    private static final int STRIPE_W = 2;
    private static final int PAD_LEFT = 10;
    private static final int PAD_RIGHT = 12;
    private static final int PAD_Y = 10;
    private static final int CONTENT_W = PANEL_W - STRIPE_W - PAD_LEFT - PAD_RIGHT;

    private RcuAccessPayloads.Snapshot data;

    private final Panel panel;
    private final Row shellRow;
    private final Column bodyColumn;
    private final RcuHeader header;
    private final Label readOnlyLabel;
    private final Toggle toggle;
    private final Label stateLabel;
    private final Label feedbackLabel;

    public RcuOutputScreen(RcuAccessPayloads.Snapshot initial) {
        this(initial, new Column(0, Alignment.CENTER, Alignment.CENTER));
    }

    private RcuOutputScreen(RcuAccessPayloads.Snapshot initial, Column rootColumn) {
        super(Component.translatable("screen.create_rc.rcu_output.title"), rootColumn, RcuTheme.THEME);
        this.data = initial;
        this.header = new RcuHeader(Component.translatable("screen.create_rc.rcu_output.heading"), this::back);
        this.readOnlyLabel = new Label(Component.empty(), RcuTheme.PALETTE.warning());
        this.toggle = new Toggle(Component.translatable("screen.create_rc.rcu_output.toggle"),
                initial.redstoneOutput(), this::flipped);
        this.stateLabel = new Label(Component.empty());
        this.feedbackLabel = new Label(Component.empty());

        this.bodyColumn = new Column(4, Alignment.START, Alignment.STRETCH);
        buildBody();
        this.shellRow = new Row(0, Alignment.START, Alignment.STRETCH);
        this.panel = new Panel(this.shellRow, Insets.ZERO);
        rootColumn.add(panel);
        syncView();
    }

    private void buildBody() {
        bodyColumn.add(Spacer.fixed(1, PAD_Y - 4));
        header.addTo(bodyColumn);
        bodyColumn.add(new Divider(Divider.Orientation.HORIZONTAL, 1, null, Insets.symmetric(0, 2)));

        Row sectionHeader = new Row(4, Alignment.START, Alignment.CENTER);
        sectionHeader.add(new Label(Component.translatable("screen.create_rc.rcu_output.section"),
                RcuTheme.PALETTE.mutedText()));
        sectionHeader.add(Spacer.flex());
        sectionHeader.add(readOnlyLabel);
        bodyColumn.add(sectionHeader);

        Row toggleRow = new Row(6, Alignment.START, Alignment.CENTER);
        toggleRow.add(toggle);
        toggleRow.add(Spacer.flex());
        toggleRow.add(stateLabel);
        bodyColumn.add(toggleRow);

        bodyColumn.add(note("screen.create_rc.rcu_output.hint"));
        bodyColumn.add(note("screen.create_rc.rcu_output.hint.default"));

        bodyColumn.add(feedbackLabel);
        bodyColumn.add(Spacer.fixed(1, PAD_Y - 4));
    }

    private static Label note(String key) {
        Label label = new Label(Component.translatable(key), RcuTheme.PALETTE.mutedText())
                .setOverflow(UiText.Overflow.WRAP, 4);
        label.setPreferredSize(CONTENT_W, null);
        return label;
    }

    /** The toggle changed: ask the server, unless it only caught up with a snapshot. */
    private void flipped(boolean enabled) {
        if (!data.canEdit() || enabled == data.redstoneOutput()) {
            return;
        }
        PacketDistributor.sendToServer(new RcuAccessPayloads.SetRedstoneOutput(data.rcuId(), enabled));
    }

    /** Back to the home, with what this screen last heard from the server. */
    private void back() {
        Minecraft.getInstance().setScreen(new RcuHomeScreen(data));
    }

    @Override
    public boolean isFor(UUID rcuId) {
        return data.rcuId().equals(rcuId);
    }

    @Override
    public void update(RcuAccessPayloads.Snapshot updated) {
        this.data = updated;
        syncView();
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

    private void syncView() {
        for (var child : List.copyOf(shellRow.children())) {
            shellRow.remove(child);
        }
        int stripe = RcuHeader.isActive(data) ? RcuTheme.PALETTE.success() : RcuTheme.ACCENT_IDLE;
        shellRow.add(new Divider(Divider.Orientation.VERTICAL, STRIPE_W, stripe, Insets.ZERO));
        shellRow.add(Spacer.fixed(PAD_LEFT, 1));
        shellRow.add(bodyColumn);
        shellRow.add(Spacer.fixed(PAD_RIGHT, 1));

        header.sync(data);
        readOnlyLabel.setText(data.canEdit()
                ? Component.empty()
                : Component.translatable("screen.create_rc.rcu_access.read_only"));
        // A refused change, or one made by someone else, puts the toggle back where the server has it.
        toggle.setSelected(data.redstoneOutput());
        toggle.setEnabled(data.canEdit());
        stateLabel.setText(stateText(data.redstoneOutput()));

        int feedbackColor = data.feedbackError() ? RcuTheme.PALETTE.error() : RcuTheme.PALETTE.success();
        feedbackLabel.setText(data.feedbackKey().isEmpty() ? Component.empty()
                : (data.feedbackArg().isEmpty()
                ? Component.translatable(data.feedbackKey())
                : Component.translatable(data.feedbackKey(), data.feedbackArg())).withColor(feedbackColor));
    }

    /** "On" in green or "Off" muted, as the home also shows it. */
    static Component stateText(boolean enabled) {
        return Component.translatable(enabled ? "screen.create_rc.rcu_output.state.on"
                        : "screen.create_rc.rcu_output.state.off")
                .withColor(enabled ? RcuTheme.PALETTE.success() : RcuTheme.PALETTE.mutedText());
    }
}
