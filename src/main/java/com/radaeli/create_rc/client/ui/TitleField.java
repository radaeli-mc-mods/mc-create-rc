package com.radaeli.create_rc.client.ui;

import com.radaeli.create_rc.client.RcGuiIcons;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiText;
import com.radaeli.ruilib.ui.UiTextStyle;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;

/**
 * A title that is edited in place: it reads as the text of a {@link TitlePlate}, with a pencil after it, and a click
 * turns it into what is typed, with no frame around. Enter or a click elsewhere keeps the text, Escape does not. An
 * empty text goes back to the title it stands for.
 */
public final class TitleField extends UiComponent {
    private static final int PENCIL_GAP = 4;
    private static final String[] PENCIL = {".....#.", "....###", "...###.", "..###..", ".###...", "#.#....", "##....."};

    private final Component fallback;
    private final int maxLength;
    private final Consumer<String> changed;
    private String text = "";
    private EditBox box;
    private boolean editing;
    private boolean clickedBefore;

    /**
     * @param fallback what stands there without a text
     * @param changed  told of the text when it changes
     */
    public TitleField(Component fallback, int maxLength, Consumer<String> changed) {
        this.fallback = fallback;
        this.maxLength = maxLength;
        this.changed = changed;
    }

    /** The text as the server has it; what is being typed stays. */
    public void setText(String text) {
        this.text = text;
    }

    private Component shown() {
        return text.isEmpty() ? fallback : Component.literal(text);
    }

    private int textRoom() {
        return Math.max(0, bounds().width() - PENCIL_GAP - PENCIL.length);
    }

    private int textY() {
        return bounds().y() + (bounds().height() - 8) / 2;
    }

    /** Keeps what was typed once the field is left. The screen calls it every tick and when it closes. */
    public void settle() {
        if (editing && !isFocused()) {
            finish(true);
        }
    }

    private void begin() {
        Font font = Minecraft.getInstance().font;
        box = new EditBox(font, bounds().x(), textY(), Math.max(1, bounds().width()), 8, fallback);
        box.setBordered(false);
        box.setMaxLength(maxLength);
        box.setTextColor(RcTheme.TEXT);
        box.setValue(text);
        box.setFocused(true);
        box.moveCursorToEnd(false);
        box.setHighlightPos(0);
        editing = true;
        clickedBefore = false;
    }

    private void finish(boolean keep) {
        String typed = box.getValue().strip();
        editing = false;
        box = null;
        if (keep && !typed.equals(text)) {
            text = typed;
            changed.accept(typed);
        }
    }

    @Override
    protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
        return new UiSize(font.width(shown()) + PENCIL_GAP + PENCIL.length, 9).constrain(maxWidth, maxHeight);
    }

    @Override
    protected void layoutChildren(Font font, UiTheme theme) {
        if (box != null) {
            box.setX(bounds().x());
            box.setY(textY());
            box.setWidth(Math.max(1, bounds().width()));
        }
    }

    @Override
    public void render(UiContext context) {
        if (editing) {
            if (box.getValue().isEmpty()) {
                UiPaint.text(context, UiText.ellipsize(context.font(), fallback, bounds().width()), bounds().x(), textY(),
                        RcTheme.MUTED, UiTextStyle.BODY);
            }
            box.render(context.graphics(), (int) context.mouseX(), (int) context.mouseY(), 0F);
            return;
        }
        boolean hovered = bounds().contains(context.mouseX(), context.mouseY());
        FormattedCharSequence cut = UiText.ellipsize(context.font(), shown(), textRoom());
        UiPaint.text(context, cut, bounds().x(), textY(), RcTheme.TEXT, UiTextStyle.BODY);
        pencil(context, bounds().x() + context.font().width(cut) + PENCIL_GAP, hovered ? RcTheme.COPPER : RcTheme.MUTED);
    }

    private void pencil(UiContext context, int x, int color) {
        for (int row = 0; row < PENCIL.length; row++) {
            for (int column = 0; column < PENCIL[row].length(); column++) {
                if (PENCIL[row].charAt(column) == '#') {
                    UiPaint.rect(context, new Bounds(x + column, textY() + row, 1, 1), color);
                }
            }
        }
    }

    /** Nothing covers the text while it is typed. */
    @Override
    public Tooltip tooltip() {
        return editing ? null : super.tooltip();
    }

    @Override
    public Tooltip tooltipAt(double mouseX, double mouseY) {
        return editing ? null : super.tooltipAt(mouseX, mouseY);
    }

    @Override
    public boolean isFocusable() {
        return true;
    }

    @Override
    public void setFocused(boolean focused) {
        super.setFocused(focused);
        if (isFocused() && !editing) {
            begin();
        }
    }

    @Override
    public boolean capturesTyping() {
        return editing && isFocused();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!editing || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        // The first click starts the edit with everything selected; the next ones place the cursor.
        if (clickedBefore) {
            box.mouseClicked(mouseX, Math.max(box.getY(), Math.min(box.getY() + box.getHeight() - 1, mouseY)), button);
        }
        clickedBefore = true;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!editing) {
            return false;
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                super.setFocused(false);
                finish(true);
            }
            case GLFW.GLFW_KEY_ESCAPE -> {
                super.setFocused(false);
                finish(false);
            }
            default -> {
                return box.keyPressed(keyCode, scanCode, modifiers);
            }
        }
        return true;
    }

    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        return editing && box.charTyped(codePoint, modifiers);
    }
}
