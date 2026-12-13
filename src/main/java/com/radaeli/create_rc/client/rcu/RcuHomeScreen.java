package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.UpgradeImpact;
import com.radaeli.ruilib.ui.Alignment;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Button;
import com.radaeli.ruilib.ui.ButtonVariant;
import com.radaeli.ruilib.ui.Column;
import com.radaeli.ruilib.ui.Divider;
import com.radaeli.ruilib.ui.Insets;
import com.radaeli.ruilib.ui.ItemPreview;
import com.radaeli.ruilib.ui.Label;
import com.radaeli.ruilib.ui.Panel;
import com.radaeli.ruilib.ui.Row;
import com.radaeli.ruilib.ui.ScrollView;
import com.radaeli.ruilib.ui.Spacer;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiIcon;
import com.radaeli.ruilib.ui.UiIcons;
import com.radaeli.ruilib.ui.UiScreen;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * The RCU's home (A3), opened by right-clicking the block: a summary of the installation, upgrades first. Each
 * upgrade slot is a card built from the lines the server sent for it ({@link RcuAccessPayloads.UpgradeCard}), so a
 * new upgrade type shows up here without code of its own. Below the upgrades, the access mode in one line, then
 * whether the RCU emits redstone while piloted. Each section ends with the button to its own screen, which comes
 * back here.
 */
public final class RcuHomeScreen extends UiScreen implements RcuSnapshotView {
    private static final int PANEL_W = 268;
    private static final int STRIPE_W = 2;
    private static final int PAD_LEFT = 10;
    private static final int PAD_RIGHT = 12;
    private static final int PAD_Y = 10;
    private static final int CONTENT_W = PANEL_W - STRIPE_W - PAD_LEFT - PAD_RIGHT;
    private static final int CARD_PAD = 6;
    private static final int ICON_BOX = 22;
    private static final int CARD_GAP = 4;
    private static final int FLOW_BUTTON_W = 104;

    private RcuAccessPayloads.Snapshot data;

    private final Panel panel;
    private final Row shellRow;
    private final Column bodyColumn;
    private final RcuHeader header;
    private final Label installedLabel;
    private final ScrollView cardsView;
    private final Button upgradesButton;
    private final Row modeRow;
    private final Row outputRow;

    public RcuHomeScreen(RcuAccessPayloads.Snapshot initial) {
        this(initial, new Column(0, Alignment.CENTER, Alignment.CENTER));
    }

    private RcuHomeScreen(RcuAccessPayloads.Snapshot initial, Column rootColumn) {
        super(Component.translatable("screen.create_rc.rcu_access.title"), rootColumn, RcuTheme.THEME);
        this.data = initial;
        this.header = new RcuHeader(Component.translatable("screen.create_rc.rcu_access.title"), null);
        this.installedLabel = new Label(Component.empty(), RcuTheme.PALETTE.mutedText());
        this.cardsView = new ScrollView(CARD_GAP);
        this.upgradesButton = new Button(Component.translatable("screen.create_rc.rcu_home.manage_upgrades"),
                () -> PacketDistributor.sendToServer(new RcuAccessPayloads.OpenUpgrades(data.rcuId())))
                .setVariant(ButtonVariant.PRIMARY);
        this.upgradesButton.setPreferredSize(FLOW_BUTTON_W, 18);
        this.modeRow = new Row(6, Alignment.START, Alignment.CENTER);
        this.outputRow = new Row(6, Alignment.START, Alignment.CENTER);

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

        Row upgradesHeader = new Row(4, Alignment.START, Alignment.CENTER);
        upgradesHeader.add(new Label(Component.translatable("screen.create_rc.rcu_home.section.upgrades"),
                RcuTheme.PALETTE.mutedText()));
        upgradesHeader.add(Spacer.flex());
        upgradesHeader.add(installedLabel);
        bodyColumn.add(upgradesHeader);
        bodyColumn.add(cardsView);
        bodyColumn.add(flowRow(upgradesButton));

        bodyColumn.add(new Divider(Divider.Orientation.HORIZONTAL, 1, null, Insets.symmetric(0, 2)));

        bodyColumn.add(new Label(Component.translatable("screen.create_rc.rcu_access.section.mode"),
                RcuTheme.PALETTE.mutedText()));
        bodyColumn.add(modeRow);
        Button accessButton = new Button(Component.translatable("screen.create_rc.rcu_home.access_settings"),
                () -> Minecraft.getInstance().setScreen(new RcuAccessScreen(data)));
        accessButton.setPreferredSize(FLOW_BUTTON_W, 18);
        bodyColumn.add(flowRow(accessButton));

        bodyColumn.add(new Divider(Divider.Orientation.HORIZONTAL, 1, null, Insets.symmetric(0, 2)));

        bodyColumn.add(new Label(Component.translatable("screen.create_rc.rcu_output.section"),
                RcuTheme.PALETTE.mutedText()));
        bodyColumn.add(outputRow);
        Button outputButton = new Button(Component.translatable("screen.create_rc.rcu_home.output_settings"),
                () -> Minecraft.getInstance().setScreen(new RcuOutputScreen(data)));
        outputButton.setPreferredSize(FLOW_BUTTON_W, 18);
        bodyColumn.add(flowRow(outputButton));

        bodyColumn.add(Spacer.fixed(1, PAD_Y - 4));
    }

    private static Row flowRow(Button button) {
        Row row = new Row(0, Alignment.START, Alignment.CENTER);
        row.add(Spacer.flex());
        row.add(button);
        return row;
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

    @Override
    protected void layoutRoot(UiTheme theme) {
        // The cards take what they need, up to what the window leaves once the rest of the panel is laid out.
        int wanted = cardsHeight();
        int available = height > 0 ? Math.max(ICON_BOX + 2 * CARD_PAD, height - 170) : wanted;
        cardsView.setPreferredSize(CONTENT_W, Math.min(wanted, available));
        super.layoutRoot(theme);
    }

    private int cardsHeight() {
        Font font = Minecraft.getInstance().font;
        int total = 0;
        for (UiComponent card : cardsView.children()) {
            total += card.measure(font, theme(), CONTENT_W, Integer.MAX_VALUE).height() + CARD_GAP;
        }
        return Math.max(0, total - CARD_GAP);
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

        long installed = data.upgrades().stream().filter(card -> !card.installed().isEmpty()).count();
        installedLabel.setText(Component.translatable("screen.create_rc.rcu_home.installed",
                installed, data.upgrades().size()));
        for (var child : List.copyOf(cardsView.children())) {
            cardsView.remove(child);
        }
        for (RcuAccessPayloads.UpgradeCard card : data.upgrades()) {
            cardsView.add(card(card));
        }

        upgradesButton.setEnabled(data.canEdit());
        upgradesButton.tooltip(data.canEdit()
                ? Component.translatable("screen.create_rc.rcu_home.manage_upgrades.tip")
                : Component.translatable("screen.create_rc.rcu_home.owner_only"));

        rebuildMode();
        rebuildOutput();
    }

    private void rebuildOutput() {
        for (var child : List.copyOf(outputRow.children())) {
            outputRow.remove(child);
        }
        outputRow.add(new IconView(UiIcons.TRANSFER, data.redstoneOutput()
                ? RcuTheme.PALETTE.success() : RcuTheme.PALETTE.mutedText()));
        outputRow.add(new Label(RcuOutputScreen.stateText(data.redstoneOutput())));
        outputRow.add(new Label(Component.translatable(data.redstoneOutput()
                ? "screen.create_rc.rcu_home.output_hint.on"
                : "screen.create_rc.rcu_home.output_hint.off"), RcuTheme.PALETTE.mutedText()));
    }

    /** One upgrade slot: the item (or an empty socket) on the left, its name and impact lines on the right. */
    private UiComponent card(RcuAccessPayloads.UpgradeCard card) {
        boolean empty = card.installed().isEmpty();
        int textW = CONTENT_W - 2 * CARD_PAD - ICON_BOX - 8;

        Column text = new Column(2, Alignment.START, Alignment.STRETCH);
        Row title = new Row(4, Alignment.START, Alignment.CENTER);
        title.add(new Label(Component.translatable(card.typeKey()).withStyle(style -> style.withBold(true)),
                RcuTheme.PALETTE.mutedText()));
        title.add(Spacer.flex());
        title.add(new Label(empty
                ? Component.translatable("screen.create_rc.rcu_home.empty_slot")
                : card.installed().getHoverName().copy(),
                empty ? RcuTheme.PALETTE.disabled() : RcuTheme.PALETTE.accent())
                .setOverflow(UiText.Overflow.ELLIPSIS, 1));
        text.add(title);
        text.add(Spacer.fixed(1, 1));

        for (RcuAccessPayloads.ImpactLine line : card.lines()) {
            int color = RcuTheme.color(UpgradeImpact.Emphasis.ofOrdinal(line.emphasis()));
            MutableComponent value = Component.translatable(line.valueKey(), line.args().toArray());
            if (line.labelKey().isEmpty()) {
                Label note = new Label(value, color).setOverflow(UiText.Overflow.WRAP, 3);
                note.setPreferredSize(textW, null);
                text.add(note);
            } else {
                Row row = new Row(6, Alignment.START, Alignment.CENTER);
                row.add(new Label(Component.translatable(line.labelKey()), RcuTheme.PALETTE.mutedText()));
                row.add(Spacer.flex());
                row.add(new Label(value, color));
                text.add(row);
            }
        }

        Panel socket = new Panel(empty ? Spacer.fixed(16, 16) : new ItemPreview(card.installed(), 16), Insets.all(3))
                .setBackground(RcuTheme.WELL);
        socket.setPreferredSize(ICON_BOX, ICON_BOX);

        Row content = new Row(8, Alignment.START, Alignment.START);
        content.add(socket);
        content.add(text);
        return new Panel(content, Insets.all(CARD_PAD))
                .setBackground(RcuTheme.PALETTE.card());
    }

    private void rebuildMode() {
        for (var child : List.copyOf(modeRow.children())) {
            modeRow.remove(child);
        }
        AccessMode[] modes = AccessMode.values();
        AccessMode mode = modes[Math.max(0, Math.min(modes.length - 1, data.modeOrdinal()))];
        String key = mode.name().toLowerCase(Locale.ROOT);
        modeRow.add(new IconView(switch (mode) {
            case PUBLIC -> UiIcons.LOCK_OPEN;
            case PRIVATE -> UiIcons.LOCK_CLOSED;
            case SHARED -> UiIcons.QUEUE;
        }, RcuTheme.PALETTE.accent()));
        modeRow.add(new Label(Component.translatable("access.create_rc.mode." + key), RcuTheme.TEXT_PRIMARY));
        modeRow.add(new Label(Component.translatable("screen.create_rc.rcu_access.mode_hint." + key),
                RcuTheme.PALETTE.mutedText()));
        if (mode == AccessMode.SHARED) {
            modeRow.add(Spacer.flex());
            modeRow.add(new Label(Component.translatable("screen.create_rc.rcu_home.shared_count", data.allowed().size()),
                    RcuTheme.PALETTE.mutedText()));
        }
    }

    /** A single R-UI icon, drawn in one colour. */
    private static final class IconView extends UiComponent {
        private final UiIcon icon;
        private final int color;

        IconView(UiIcon icon, int color) {
            this.icon = icon;
            this.color = color;
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return new UiSize(icon.width(font, theme), icon.height(font, theme));
        }

        @Override
        public void render(UiContext context) {
            Bounds bounds = bounds();
            icon.render(context, bounds.x(), bounds.y(), color);
        }
    }
}
