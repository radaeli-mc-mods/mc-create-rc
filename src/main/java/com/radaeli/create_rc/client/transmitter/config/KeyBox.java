package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.transmitter.TransmitterUi;
import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.KeyLabels;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The key of a slot. A click starts the capture and the next key or mouse button is taken. On an axis moved by the mouse
 * or a gamepad the keys do nothing, so it names what moves the axis instead.
 */
final class KeyBox extends UiComponent {
    static final int WIDTH = 46;
    static final int HEIGHT = 16;

    private final ConfigEditor editor;
    private final ControlLayout.Slot slot;

    KeyBox(ConfigEditor editor, ControlLayout.Slot slot) {
        this.editor = editor;
        this.slot = slot;
    }

    @Override
    protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
        return new UiSize(WIDTH, HEIGHT).constrain(maxWidth, maxHeight);
    }

    private boolean isCapturing() {
        return slot.ref().equals(editor.capturing());
    }

    /** The key's name, or the few letters the drawings use when it does not fit. */
    private String label(Font font) {
        AxisSource source = editor.sourceOf(slot);
        if (source != null) {
            return TransmitterUi.sourceName(source).getString();
        }
        KeyRef key = editor.key(slot);
        String name = TransmitterUi.keyName(key).getString();
        return font.width(name) <= bounds().width() - 4 || key.isNone() ? name : KeyLabels.shortName(key, name);
    }

    @Override
    public void render(UiContext context) {
        Bounds b = bounds();
        boolean capturing = isCapturing();
        boolean hover = b.contains(context.mouseX(), context.mouseY());
        UiPaint.rect(context, b, capturing ? RcTheme.AMBER : hover || isFocused() ? RcTheme.EDGE_LIGHT : RcTheme.EDGE);
        UiPaint.rect(context, new Bounds(b.x() + 1, b.y() + 1, b.width() - 2, b.height() - 2), RcTheme.WELL);
        String text = capturing ? "..." : label(context.font());
        int color = capturing ? RcTheme.AMBER : editor.sourceOf(slot) != null ? RcTheme.COPPER
                : editor.key(slot).isNone() ? RcTheme.OFF : RcTheme.COBALT;
        String shown = context.font().plainSubstrByWidth(text, b.width() - 4);
        UiPaint.text(context, shown, b.x() + (b.width() - context.font().width(shown)) / 2, b.y() + (b.height() - 8) / 2, color);
    }

    private void activate() {
        if (editor.sourceOf(slot) == null) {
            editor.capture(slot.ref());
            ConfigEditor.click();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        activate();
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode != GLFW.GLFW_KEY_ENTER && keyCode != GLFW.GLFW_KEY_SPACE) {
            return false;
        }
        activate();
        return true;
    }

    @Override
    public boolean isFocusable() {
        return true;
    }

    @Override
    public Tooltip tooltipAt(double mouseX, double mouseY) {
        AxisSource source = editor.sourceOf(slot);
        if (source != null) {
            return Tooltip.of(Component.translatable("gui.create_rc.transmitter.key.source", TransmitterUi.sourceName(source)));
        }
        Component hint = Component.translatable("gui.create_rc.transmitter.key.hint").withColor(RcTheme.MUTED);
        KeyRef key = editor.key(slot);
        return key.isNone() ? Tooltip.of(hint) : Tooltip.of(TransmitterUi.keyName(key), hint);
    }
}
