package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.transmitter.TransmitterUi;
import com.radaeli.create_rc.client.ui.RcPanel;
import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.client.ui.TitlePlate;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.Transmitters;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.AxisGroup;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.net.ConfigPayloads;
import com.radaeli.ruilib.ui.AbsoluteLayout;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Button;
import com.radaeli.ruilib.ui.InventoryGrid;
import com.radaeli.ruilib.ui.QuickFillTarget;
import com.radaeli.ruilib.ui.Tabs;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * What each control of a transmitter sends and which key works it. The buttons are a list and each stick has a tab with
 * its directions in place; a whole signal is dragged from one control to another, over a tab if need be. The bindings are
 * the server's: every change is a request answered with a fresh view ({@link #update}), and it applies at once.
 */
public final class TransmitterConfigScreen extends UiScreen {
    private static final int MAX_W = 312;
    private static final int MAX_H = 300;
    private static final int PAD = 6;
    private static final int TABS_Y = 20;
    private static final int GRID_W = 162;
    private static final int GRID_H = 77;
    private static final int NOTICE_H = 10;

    private final ConfigEditor editor;
    private final AbsoluteLayout body;
    private final UiComponent panel;
    private final Tabs tabs = new Tabs();
    private final List<ConfigTab> pages = new ArrayList<>();
    private final Header header;
    private final Notice notice = new Notice();
    private final InventoryGrid grid = InventoryGrid.playerInventory().setColumns(9).setSlotSize(18).setGap(0);

    public TransmitterConfigScreen(ConfigPayloads.View view) {
        this(view, new AbsoluteLayout());
    }

    private TransmitterConfigScreen(ConfigPayloads.View view, AbsoluteLayout root) {
        super(title(view), root, RcTheme.THEME);
        this.editor = new ConfigEditor(view, toast -> toastHost().show(toast), this::refresh);
        this.body = new AbsoluteLayout();
        this.panel = RcPanel.plate(body);
        root.addAt(panel, new Bounds(0, 0, MAX_W, MAX_H));
        this.header = new Header();
        page("buttons", new ButtonsTab(editor, buttons(false)));
        if (editor.layout.buttonCount() > editor.layout.bodyButtonCount()) {
            page("keypad", new ButtonsTab(editor, buttons(true)));
        }
        List<AxisGroup> groups = AxisGroup.of(editor.layout);
        for (AxisGroup group : groups) {
            page(groups.size() == 1 ? "stick" : group.kind().name().toLowerCase(Locale.ROOT), new StickTab(editor, group));
        }
        tabs.setOnSelectionChanged(index -> pageOpened());
    }

    private static Component title(ConfigPayloads.View view) {
        TransmitterTier[] tiers = TransmitterTier.values();
        return Component.translatable("item.create_rc."
                + tiers[Math.max(0, Math.min(tiers.length - 1, view.tier()))].modelId());
    }

    private List<ControlLayout.Slot> buttons(boolean keypad) {
        List<String> ids = editor.layout.buttons().stream().filter(button -> button.keypad() == keypad)
                .map(ControlLayout.Button::id).toList();
        return editor.layout.slots().stream().filter(slot -> !slot.isAxis() && ids.contains(slot.id())).toList();
    }

    private void page(String key, ConfigTab page) {
        pages.add(page);
        tabs.addTab(Component.translatable("gui.create_rc.transmitter.tab." + key), page);
    }

    private ConfigTab page() {
        return pages.get(tabs.selectedIndex());
    }

    /** The slot the details and a shift-click are about is always one the player can see. */
    private void pageOpened() {
        if (page().selectedCell() == null) {
            editor.select(page().cells().get(0).ref());
        }
    }

    /** Opens a tab by its place, for the visual review. */
    public void openTab(int index) {
        tabs.select(Math.max(0, Math.min(pages.size() - 1, index)));
    }

    public int tabCount() {
        return pages.size();
    }

    /** Whether this is the screen of configuration session {@code id}. */
    public boolean isFor(int id) {
        return editor.session == id;
    }

    @Override
    protected void layoutRoot(UiTheme theme) {
        int w = Math.min(MAX_W, width - 4);
        int h = Math.min(MAX_H, height - 4);
        root().layout(font, theme, new Bounds(0, 0, width, height));
        for (UiComponent child : List.copyOf(body.children())) {
            body.remove(child);
        }
        int inner = w - 2;
        int gridY = h - 2 - 4 - GRID_H;
        int noticeY = gridY - NOTICE_H - 2;
        body.addAt(header, new Bounds(0, 0, inner, TitlePlate.HEIGHT));
        body.addAt(tabs, new Bounds(PAD - 1, TABS_Y, inner - 2 * (PAD - 1), noticeY - 1 - TABS_Y));
        body.addAt(notice, new Bounds(PAD - 1, noticeY, inner - 2 * (PAD - 1), NOTICE_H));
        body.addAt(grid, new Bounds((inner - GRID_W) / 2, gridY, GRID_W, GRID_H));
        panel.layout(font, theme, new Bounds((width - w) / 2, (height - h) / 2, w, h));
    }

    private void refresh() {
        pages.forEach(ConfigTab::refresh);
        if (width > 0) {
            layoutRoot(theme());
        }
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
        editor.send(new ConfigPayloads.CloseConfig(editor.session));
        super.removed();
    }

    /* Server answers. */

    /** The transmitter as it is now; after a search, goes to the first control it filled. */
    public void update(ConfigPayloads.View view) {
        if (!isFor(view.session())) {
            return;
        }
        String found = editor.receive(view.bindings());
        refresh();
        if (found != null) {
            show(found);
        }
    }

    private void show(String ref) {
        for (int i = 0; i < pages.size(); i++) {
            ConfigTab page = pages.get(i);
            for (SignalCell cell : page.cells()) {
                if (cell.ref().equals(ref)) {
                    editor.select(ref);
                    tabs.select(i);
                    page.reveal(cell);
                    return;
                }
            }
        }
    }

    public void importReport(ConfigPayloads.ImportReport report) {
        toastHost().show(Toast.success(Component.translatable("gui.create_rc.transmitter.copy.done", report.imported())));
        if (!report.leftOut().isEmpty()) {
            showModal(CopyDialog.leftOut(report.leftOut()));
        }
    }

    public void discoveryResult(ConfigPayloads.DiscoveryResult result) {
        String key = result.found() == 0 ? "none" : result.added() == 0 && result.notFit() == 0 ? "nothing_new" : "done";
        Component message = Component.translatable("gui.create_rc.transmitter.search." + key, result.added());
        toastHost().show(result.added() > 0 ? Toast.success(message) : Toast.info(message));
        if (result.notFit() > 0) {
            toastHost().warning(Component.translatable("gui.create_rc.transmitter.search.no_room", result.notFit()));
        }
    }

    /** Lists the signals the player asked for; the picked one goes on the control they asked it for. */
    public void pickSignal(List<ConfigPayloads.SignalEntry> signals) {
        ControlLayout.Slot slot = editor.takePicking();
        if (slot != null && modal() == null) {
            showModal(SignalDialog.pick(signals, editor.pair(slot), pair -> {
                closeModal();
                editor.setFrequency(slot, pair.first(), pair.second());
            }));
        }
    }

    /* Input. */

    /** The controllers carried that can be copied, to pick one. */
    public void openCopy() {
        if (minecraft != null && minecraft.player != null) {
            showModal(CopyDialog.pick(minecraft.player.getInventory(), editor.tier, slot -> {
                closeModal();
                editor.copyFrom(slot);
            }));
        }
    }

    /** A shift-click on the inventory fills the control the player picked. */
    @Override
    protected QuickFillTarget quickFillTarget() {
        SignalCell cell = page().selectedCell();
        return cell == null ? null : cell.frequency;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (modal() != null) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        SignalCell cell = page().cellAt(mouseX, mouseY);
        boolean onKeyBox = cell != null && cell.key.bounds().contains(mouseX, mouseY);
        if (editor.capturing() != null && !(button == GLFW.GLFW_MOUSE_BUTTON_LEFT && onKeyBox)) {
            bind(KeyRef.mouse(button));
            return true;
        }
        if (cell != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            if (editor.swapping() != null) {
                editor.swap(editor.swapping(), cell.ref());
                return true;
            }
            if (!cell.ref().equals(editor.selected())) {
                editor.select(cell.ref());
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (editor.capturing() != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                editor.capture(null);
            } else {
                bind(keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE ? KeyRef.NONE : KeyRef.key(keyCode));
            }
            return true;
        }
        if (editor.swapping() != null && keyCode == GLFW.GLFW_KEY_ESCAPE && modal() == null) {
            editor.startSwap(null);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void bind(KeyRef key) {
        String ref = editor.capturing();
        editor.layout.slot(ref).ifPresent(slot -> editor.setKey(slot, key));
        editor.capture(null);
    }

    /** Whether a transmitter of this tier on the player is bound to an RCU, which a search needs. */
    private boolean isBound() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && Stream.of(player.getMainHandItem(), player.getOffhandItem(), Transmitters.worn(player))
                .anyMatch(this::isBoundTransmitter);
    }

    private boolean isBoundTransmitter(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty() && TransmitterBindings.tierOf(stack) == editor.tier
                && stack.get(ModContent.RCU_BINDING.get()) != null;
    }

    /** The title with the two ways to fill the transmitter at once. */
    private final class Header extends UiContainer {
        private static final int BUTTON_H = 14;
        private final TitlePlate plate = new TitlePlate(getTitle());
        private final Button copy = new Button(Component.translatable("gui.create_rc.transmitter.copy"),
                TransmitterConfigScreen.this::openCopy);
        private final Button search = new Button(Component.translatable("gui.create_rc.transmitter.search"), editor::search);

        Header() {
            boolean bound = isBound();
            plate.setState(Component.empty(), bound ? RcTheme.GREEN : RcTheme.MUTED);
            plate.tooltip(Component.translatable(bound ? "gui.create_rc.transmitter.bound" : "gui.create_rc.transmitter.unbound"));
            copy.tooltip(Component.translatable("gui.create_rc.transmitter.copy.hint"));
            search.setEnabled(bound);
            Component hint = Component.translatable("gui.create_rc.transmitter.search.hint");
            search.tooltip(bound ? Tooltip.of(hint)
                    : Tooltip.of(hint, Component.translatable("gui.create_rc.transmitter.unbound").withColor(RcTheme.AMBER)));
            add(plate);
            add(copy);
            add(search);
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return new UiSize(maxWidth, TitlePlate.HEIGHT);
        }

        @Override
        protected void layoutChildren(Font font, UiTheme theme) {
            Bounds b = bounds();
            int searchW = search.measure(font, theme, b.width(), BUTTON_H).width();
            int copyW = copy.measure(font, theme, b.width(), BUTTON_H).width();
            int x = b.right() - 2 - searchW;
            search.layout(font, theme, new Bounds(x, b.y() + 1, searchW, BUTTON_H + 1));
            x -= copyW + 2;
            copy.layout(font, theme, new Bounds(x, b.y() + 1, copyW, BUTTON_H + 1));
            plate.layout(font, theme, new Bounds(b.x(), b.y(), x - 2 - b.x(), TitlePlate.HEIGHT));
        }

        @Override
        public void render(UiContext context) {
            Bounds b = bounds();
            UiPaint.rect(context, b, RcTheme.CARD);
            UiPaint.rect(context, new Bounds(b.x(), b.bottom() - 1, b.width(), 1), RcTheme.EDGE);
            super.render(context);
        }
    }

    /** What the next click or key does, in one line. */
    private final class Notice extends UiComponent {
        private Component text() {
            if (editor.capturing() != null) {
                return Component.translatable("gui.create_rc.transmitter.notice.key", TransmitterUi.slotName(editor.capturing()));
            }
            if (editor.swapping() != null) {
                return Component.translatable("gui.create_rc.transmitter.notice.swap", TransmitterUi.slotName(editor.swapping()));
            }
            return Component.translatable("gui.create_rc.transmitter.notice.drag");
        }

        @Override
        protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
            return new UiSize(maxWidth, NOTICE_H);
        }

        @Override
        public boolean contentFits(Font font, UiTheme theme) {
            return UiText.width(font, text(), theme) <= bounds().width();
        }

        @Override
        public void render(UiContext context) {
            Component text = text();
            boolean waiting = editor.capturing() != null || editor.swapping() != null;
            UiPaint.text(context, text, bounds().centerX() - context.font().width(text) / 2, bounds().y() + 1,
                    waiting ? RcTheme.AMBER : RcTheme.MUTED);
        }
    }
}
