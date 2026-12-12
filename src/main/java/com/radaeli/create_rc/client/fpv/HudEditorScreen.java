package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.systems.RenderSystem;
import com.radaeli.create_rc.client.RcGuiIcons;
import com.radaeli.create_rc.client.rcu.RcuTheme;
import com.radaeli.create_rc.client.transmitter.TransmitterHud;
import com.radaeli.create_rc.fpv.hud.HudBox;
import com.radaeli.create_rc.fpv.hud.HudElement;
import com.radaeli.create_rc.fpv.hud.HudLayout;
import com.radaeli.ruilib.ui.Alignment;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Button;
import com.radaeli.ruilib.ui.ButtonVariant;
import com.radaeli.ruilib.ui.Column;
import com.radaeli.ruilib.ui.IconButton;
import com.radaeli.ruilib.ui.Insets;
import com.radaeli.ruilib.ui.Label;
import com.radaeli.ruilib.ui.Panel;
import com.radaeli.ruilib.ui.Row;
import com.radaeli.ruilib.ui.ScrollView;
import com.radaeli.ruilib.ui.Spacer;
import com.radaeli.ruilib.ui.Toggle;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiIcons;
import com.radaeli.ruilib.ui.UiPalette;
import com.radaeli.ruilib.ui.UiScreen;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.UiTheme;
import com.radaeli.ruilib.ui.UiTokens;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The FPV HUD editor, over the live view: every element is drawn where the layout puts it, with an outline, and can
 * be dragged, scaled with the wheel or {@code +}/{@code -}, and turned off with a right click or in the side panel,
 * which folds away to reach what is under it. The layout changes as the player works and is saved when the screen
 * closes; Cancel puts back what it was on opening.
 *
 * <p>The screen neither pauses nor dims or blurs the view. Like any screen it takes the input, so nothing is piloted
 * while it is open. It closes when the FPV session ends.
 */
public final class HudEditorScreen extends UiScreen {
    private static final int PANEL_W = 208;
    private static final int PANEL_PAD = 6;
    private static final int CONTENT_W = PANEL_W - 2 * PANEL_PAD;
    /** The panel leaves the corner blocks of the default layout in sight. */
    private static final int PANEL_TOP = 48;
    private static final int PANEL_EDGE = 4;
    private static final int CONTROL_H = 16;
    private static final int GAP = 4;
    private static final int SWITCH_W = 28;
    private static final int SCALE_W = 26;
    /** Kept clear at the right of the rows for the list's scroll bar. */
    private static final int SCROLLBAR_W = 6;
    private static final int NAME_W = CONTENT_W - SWITCH_W - SCALE_W - CONTROL_H - 3 * GAP - SCROLLBAR_W;
    private static final int FOLDED_SIZE = 16;
    /** Below this height the panel has no room for the written help; the title's tooltip still gives it. */
    private static final int HINT_MIN_PANEL_H = 220;

    private static final int GUIDE = 0x28FFFFFF;
    private static final int GUIDE_ACTIVE = 0x80D67B5B;
    private static final int OUTLINE = 0x70FFFFFF;
    private static final int OUTLINE_OFF = 0x508A93A2;
    private static final int OUTLINE_HOVER = 0xFFD67B5B;
    private static final int TAG_BG = 0xE0141619;
    private static final float OFF_ALPHA = 0.3F;
    private static final float PANEL_Z = 100F;
    /** The vanilla hotbar, which the FPV HUD slides away but returns with the player's own view. */
    private static final int HOTBAR_W = 182;
    private static final int HOTBAR_H = 22;

    /** The RCU screens' look, with no backdrop: the view stays clear behind the editor. */
    private static final UiTheme THEME = theme(RcuTheme.PALETTE);

    private final HudLayout layout;
    private final HudLayout before;
    private final Column shell;
    private final Panel panel;
    private final Column body;
    private final IconButton unfold;
    private final Label hint;
    private final ScrollView list;
    private final Button restoreAll;
    /** The panel's blocks, top to bottom. */
    private final List<UiComponent> parts;
    private final Map<HudElement, ElementRow> rows = new EnumMap<>(HudElement.class);

    private final Map<HudElement, HudContent> contents = new EnumMap<>(HudElement.class);
    private boolean folded;
    @Nullable
    private HudElement dragging;
    private int grabX;
    private int grabY;
    private double pointerX;
    private double pointerY;

    public HudEditorScreen() {
        this(new Column(0, Alignment.START, Alignment.START));
    }

    private HudEditorScreen(Column shell) {
        super(Component.translatable("hud.create_rc.editor.title"), shell, THEME);
        this.shell = shell;
        this.layout = HudLayoutStore.get();
        this.before = layout.copy();

        this.body = new Column(GAP, Alignment.START, Alignment.STRETCH);
        Row header = new Row(GAP, Alignment.START, Alignment.CENTER);
        Label title = new Label(Component.translatable("hud.create_rc.editor.title"), RcuTheme.PALETTE.text());
        title.tooltip(Component.translatable("hud.create_rc.editor.hint"));
        header.add(title);
        header.add(Spacer.flex());
        IconButton fold = new IconButton(Component.translatable("hud.create_rc.editor.hide_panel"), UiIcons.RIGHT,
                () -> setFolded(true));
        fold.setPreferredSize(CONTROL_H, CONTROL_H);
        header.add(fold);

        this.hint = new Label(Component.translatable("hud.create_rc.editor.hint"), RcuTheme.PALETTE.mutedText())
                .setOverflow(UiText.Overflow.WRAP, 5);
        hint.setPreferredSize(CONTENT_W, null);

        this.list = new ScrollView(1);
        for (HudElement element : HudElement.values()) {
            ElementRow row = new ElementRow(element);
            rows.put(element, row);
            list.add(row.component);
        }

        this.restoreAll = new Button(Component.translatable("hud.create_rc.editor.restore_all"), () -> {
            layout.resetAll();
            sync();
        });
        restoreAll.setPreferredSize(CONTENT_W, CONTROL_H);

        int half = (CONTENT_W - GAP) / 2;
        Row footer = new Row(GAP, Alignment.START, Alignment.CENTER);
        Button cancel = new Button(Component.translatable("hud.create_rc.editor.cancel"), () -> {
            layout.copyFrom(before);
            onClose();
        });
        cancel.setPreferredSize(half, CONTROL_H);
        Button done = new Button(Component.translatable("hud.create_rc.editor.done"), this::onClose)
                .setVariant(ButtonVariant.PRIMARY);
        done.setPreferredSize(half, CONTROL_H);
        footer.add(cancel);
        footer.add(done);

        this.parts = List.of(header, hint, list, restoreAll, footer);
        fillBody(true);
        this.panel = new Panel(body, Insets.all(PANEL_PAD));
        this.unfold = new IconButton(Component.translatable("hud.create_rc.editor.show_panel"), UiIcons.LEFT,
                () -> setFolded(false));
        unfold.setPreferredSize(FOLDED_SIZE, FOLDED_SIZE);
        shell.add(panel);
        sync();
    }

    private static UiTheme theme(UiPalette p) {
        UiPalette clear = new UiPalette(0x00000000, p.panel(), p.card(), p.border(), p.divider(), p.text(),
                p.mutedText(), p.accent(), p.button(), p.buttonHover(), p.buttonPressed(), p.disabled(), p.focus(),
                p.overlay(), p.success(), p.warning(), p.error());
        return new UiTheme(clear, new UiTokens(Insets.all(8), Insets.all(6), GAP, 8, 16, Insets.symmetric(4, 3),
                CONTROL_H, CONTROL_H));
    }

    /** One element's line in the panel: on or off, its name, its scale and the way back to the default. */
    private final class ElementRow {
        private final Row component = new Row(GAP, Alignment.START, Alignment.CENTER);
        private final Toggle toggle;
        private final Label scale = new Label(Component.empty(), RcuTheme.PALETTE.mutedText());
        private final IconButton reset;

        ElementRow(HudElement element) {
            this.toggle = new Toggle(Component.empty(), layout.enabled(element), on -> {
                layout.setEnabled(element, on);
                sync();
            });
            Label name = new Label(Component.translatable(element.translationKey()), RcuTheme.PALETTE.text())
                    .setOverflow(UiText.Overflow.ELLIPSIS, 1);
            name.setPreferredSize(NAME_W, null);
            toggle.setPreferredSize(SWITCH_W, CONTROL_H);
            scale.setPreferredSize(SCALE_W, null);
            this.reset = new IconButton(Component.translatable("hud.create_rc.editor.reset"), UiIcons.REFRESH, () -> {
                layout.reset(element);
                sync();
            });
            reset.setPreferredSize(CONTROL_H, CONTROL_H);
            component.add(toggle);
            component.add(name);
            component.add(scale);
            component.add(reset);
        }

        void refresh(HudElement element) {
            toggle.setSelected(layout.enabled(element));
            scale.setText(element.adjustable()
                    ? Component.translatable("hud.create_rc.editor.scale",
                    Math.round(layout.placement(element).scale() * 100F))
                    : Component.empty());
            reset.setEnabled(!layout.isDefault(element));
        }
    }

    private void fillBody(boolean withHint) {
        for (var child : List.copyOf(body.children())) {
            body.remove(child);
        }
        for (UiComponent part : parts) {
            if (withHint || part != hint) {
                body.add(part);
            }
        }
    }

    private void sync() {
        rows.forEach((element, row) -> row.refresh(element));
        restoreAll.setEnabled(!layout.isDefault());
        if (width > 0 && height > 0) {
            layoutRoot(theme());
        }
    }

    private void setFolded(boolean value) {
        folded = value;
        for (var child : List.copyOf(shell.children())) {
            shell.remove(child);
        }
        shell.add(folded ? unfold : panel);
        layoutRoot(theme());
    }

    @Override
    protected void layoutRoot(UiTheme theme) {
        if (folded) {
            shell.layout(font, theme, new Bounds(width - FOLDED_SIZE - PANEL_EDGE, (height - FOLDED_SIZE) / 2,
                    FOLDED_SIZE, FOLDED_SIZE));
            return;
        }
        int panelH = Math.max(100, height - 2 * PANEL_TOP);
        boolean withHint = panelH >= HINT_MIN_PANEL_H;
        if (body.children().contains(hint) != withHint) {
            fillBody(withHint);
        }
        // The list takes what the rest of the panel leaves, and no more than its rows need.
        int hintH = withHint ? hint.measure(font, theme, CONTENT_W, Integer.MAX_VALUE).height() + GAP : 0;
        int fixed = 2 * PANEL_PAD + 3 * CONTROL_H + 3 * GAP + hintH;
        int wanted = rows.size() * (CONTROL_H + 1);
        int listH = Math.max(CONTROL_H, Math.min(wanted, panelH - fixed));
        list.setPreferredSize(CONTENT_W, listH);
        int used = fixed + listH;
        shell.layout(font, theme, new Bounds(width - PANEL_W - PANEL_EDGE, (height - used) / 2, PANEL_W, used));
    }

    /* The canvas. */

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        pointerX = mouseX;
        pointerY = mouseY;
        measure(partialTick);
        drawGuides(graphics);
        HudElement hovered = dragging != null ? dragging : elementAt(mouseX, mouseY);
        for (Map.Entry<HudElement, HudContent> entry : contents.entrySet()) {
            HudElement element = entry.getKey();
            boolean on = layout.enabled(element);
            RenderSystem.enableBlend();
            if (!on) {
                graphics.setColor(1F, 1F, 1F, OFF_ALPHA);
            }
            HudBox box = entry.getValue().draw(graphics, layout, element);
            if (!on) {
                graphics.setColor(1F, 1F, 1F, 1F);
            }
            RcGuiIcons.drawBorder(graphics, box.x(), box.y(), box.right(), box.bottom(),
                    element == hovered ? OUTLINE_HOVER : on ? OUTLINE : OUTLINE_OFF);
        }
        HudBox box = hovered == null ? null : box(hovered);
        if (box != null) {
            drawTag(graphics, hovered, box);
        }
        // The panel goes well above the canvas: the HUD's text shadows would otherwise show through it.
        graphics.pose().pushPose();
        graphics.pose().translate(0F, 0F, PANEL_Z);
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.pose().popPose();
    }

    private void measure(float partialTick) {
        contents.clear();
        FpvHudElements.Readout readout = FpvHud.readout(partialTick);
        for (HudElement element : HudElement.values()) {
            HudContent content = element == HudElement.CONTROLLER ? TransmitterHud.content(true)
                    : FpvHudElements.of(element, readout, true, width);
            if (content != null) {
                contents.put(element, content);
            }
        }
    }

    /** The screen's centre lines and edges, and where the hotbar is in the player's own view. */
    private void drawGuides(GuiGraphics graphics) {
        int colour = dragging != null ? GUIDE_ACTIVE : GUIDE;
        graphics.fill(width / 2, 0, width / 2 + 1, height, colour);
        graphics.fill(0, height / 2, width, height / 2 + 1, colour);
        RcGuiIcons.drawBorder(graphics, 0, 0, width, height, colour);
        RcGuiIcons.drawBorder(graphics, width / 2 - HOTBAR_W / 2, height - HOTBAR_H, width / 2 + HOTBAR_W / 2, height,
                colour);
    }

    /** The element's name by its box, above it, or under it at the top of the screen. */
    private void drawTag(GuiGraphics graphics, HudElement element, HudBox box) {
        Component name = Component.translatable(element.translationKey());
        int w = font.width(name) + 6;
        int h = font.lineHeight + 4;
        int x = Math.max(0, Math.min(box.x(), width - w));
        int y = box.y() - h >= 0 ? box.y() - h : Math.min(box.bottom(), height - h);
        graphics.fill(x, y, x + w, y + h, TAG_BG);
        graphics.drawString(font, name, x + 3, y + 2, RcuTheme.PALETTE.text(), false);
    }

    @Nullable
    private HudBox box(HudElement element) {
        HudContent content = contents.get(element);
        return content == null ? null
                : layout.resolve(element, content.width(), content.height(), width, height);
    }

    private boolean overPanel(double x, double y) {
        return (folded ? unfold.bounds() : panel.bounds()).contains(x, y);
    }

    /** The topmost element under the pointer, the panel aside. */
    @Nullable
    private HudElement elementAt(double x, double y) {
        if (overPanel(x, y)) {
            return null;
        }
        HudElement[] elements = HudElement.values();
        for (int i = elements.length - 1; i >= 0; i--) {
            HudBox box = box(elements[i]);
            if (box != null && box.contains(x, y)) {
                return elements[i];
            }
        }
        return null;
    }

    /* Input. */

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        HudElement element = elementAt(mouseX, mouseY);
        if (element == null) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            layout.setEnabled(element, !layout.enabled(element));
            sync();
        } else if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && element.adjustable()) {
            HudBox box = box(element);
            if (box != null) {
                dragging = element;
                grabX = (int) mouseX - box.x();
                grabY = (int) mouseY - box.y();
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (dragging == null || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
        }
        HudContent content = contents.get(dragging);
        HudBox box = box(dragging);
        if (content != null && box != null) {
            int x = (int) mouseX - grabX;
            int y = (int) mouseY - grabY;
            // A click that does not move leaves the element as it was.
            if (x != box.x() || y != box.y()) {
                layout.move(dragging, x, y, content.width(), content.height(), width, height, !hasShiftDown());
                sync();
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragging != null && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragging = null;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        HudElement element = elementAt(mouseX, mouseY);
        if (element == null) {
            return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        }
        if (scrollY != 0) {
            layout.scaleBy(element, scrollY > 0 ? 1 : -1);
            sync();
        }
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int steps = switch (keyCode) {
            case GLFW.GLFW_KEY_EQUAL, GLFW.GLFW_KEY_KP_ADD -> 1;
            case GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_KP_SUBTRACT -> -1;
            default -> 0;
        };
        HudElement element = steps == 0 ? null : elementAt(pointerX, pointerY);
        if (element != null) {
            layout.scaleBy(element, steps);
            sync();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    /* The screen. */

    @Override
    public void tick() {
        super.tick();
        if (!FpvHud.hasSession()) {
            onClose();
        }
    }

    /** However the editor goes away, what it shows is what is kept: Cancel puts the old layout back first. */
    @Override
    public void removed() {
        HudLayoutStore.save();
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void renderBlurredBackground(float partialTick) {
        // The view behind stays sharp.
    }

    @Override
    protected void renderMenuBackground(GuiGraphics graphics) {
        // Nor is it dimmed.
    }
}
