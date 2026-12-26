package com.radaeli.create_rc.client.transmitter.config;

import com.radaeli.create_rc.client.ui.RcTheme;
import com.radaeli.create_rc.transmitter.bindings.AxisBinding;
import com.radaeli.create_rc.transmitter.control.AxisDriver;
import com.radaeli.create_rc.transmitter.control.AxisGroup;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.ControlSignals;
import com.radaeli.create_rc.transmitter.control.GamepadMath;
import com.radaeli.ruilib.ui.Bounds;
import com.radaeli.ruilib.ui.Tooltip;
import com.radaeli.ruilib.ui.UiComponent;
import com.radaeli.ruilib.ui.UiContext;
import com.radaeli.ruilib.ui.UiPaint;
import com.radaeli.ruilib.ui.UiSize;
import com.radaeli.ruilib.ui.UiTheme;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.function.Function;

/**
 * A stick to try the settings on without leaving the screen: pressing it stands for the keys, the mouse or the gamepad,
 * whichever moves each axis, and it answers through the rules that pilot. Nothing is sent.
 */
final class TestPad extends UiComponent {
    /** How far from the centre counts as holding a direction. */
    private static final double HOLD = 0.3;
    private static final int MIN_STEP_MS = 10;
    private static final int MAX_STEP_MS = 100;

    private final AxisGroup group;
    private final Function<ControlLayout.Axis, AxisBinding> settings;
    private final AxisDriver[] drivers;
    private final int[] values;
    private final boolean[] heldBack;
    private final boolean[] heldForward;
    private boolean pressed;
    private double pointerX;
    private double pointerY;
    private double movedX;
    private double movedY;
    private long last;

    TestPad(AxisGroup group, Function<ControlLayout.Axis, AxisBinding> settings) {
        this.group = group;
        this.settings = settings;
        int count = group.axes().size();
        this.drivers = new AxisDriver[count];
        this.values = new int[count];
        this.heldBack = new boolean[count];
        this.heldForward = new boolean[count];
        for (int i = 0; i < count; i++) {
            AxisBinding axis = settings.apply(group.axes().get(i));
            drivers[i] = new AxisDriver(axis.travel(), axis.sensitivity(), axis.springBack(), axis.springDelayMs());
        }
        tooltip(Component.translatable("gui.create_rc.transmitter.test"));
    }

    @Override
    protected UiSize measureIntrinsic(Font font, UiTheme theme, int maxWidth, int maxHeight) {
        return new UiSize(46, 37).constrain(maxWidth, maxHeight);
    }

    /** Where the pointer pushes an axis, -1 to 1; a trigger is pushed over its own part of the pad. */
    private double push(int index) {
        if (!pressed) {
            return 0;
        }
        Bounds b = bounds();
        if (!group.isStick()) {
            double part = (pointerX - b.x()) / b.width() * drivers.length - index;
            return part >= 0 && part < 1 ? 0.5 + part / 2 : 0;
        }
        double value = AxisGroup.isHorizontal(group.axes().get(index))
                ? (pointerX - b.centerX()) / (b.width() / 2.0) : (b.centerY() - pointerY) / (b.height() / 2.0);
        return Mth.clamp(value, -1, 1);
    }

    private void run() {
        long now = Util.getMillis();
        int dt = (int) Math.min(MAX_STEP_MS, now - last);
        if (dt < MIN_STEP_MS) {
            return;
        }
        last = now;
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        for (int i = 0; i < drivers.length; i++) {
            AxisBinding axis = settings.apply(group.axes().get(i));
            drivers[i].configure(axis.travel(), axis.sensitivity(), axis.springBack(), axis.springDelayMs());
            double push = push(i);
            values[i] = switch (axis.source().kind()) {
                case MOUSE_X -> drivers[i].mouse(movedX * scale, axis.deadZone(), dt);
                case MOUSE_Y -> drivers[i].mouse(-movedY * scale, axis.deadZone(), dt);
                case GAMEPAD_AXIS -> GamepadMath.value((float) push, axis.deadZone(), axis.sensitivity(), axis.travel());
                case KEYS -> {
                    boolean back = push < -HOLD;
                    boolean forward = push > HOLD;
                    int value = drivers[i].keys(back, forward, back && !heldBack[i], forward && !heldForward[i], dt);
                    heldBack[i] = back;
                    heldForward[i] = forward;
                    yield value;
                }
            };
        }
        movedX = 0;
        movedY = 0;
    }

    @Override
    public void render(UiContext context) {
        run();
        Bounds b = bounds();
        UiPaint.rect(context, b, RcTheme.WELL);
        UiPaint.outline(context, b, pressed ? RcTheme.COPPER : RcTheme.EDGE);
        if (group.isStick()) {
            stick(context, b);
        } else {
            triggers(context, b);
        }
    }

    private void stick(UiContext context, Bounds b) {
        UiPaint.rect(context, new Bounds(b.centerX(), b.y() + 3, 1, b.height() - 6), RcTheme.EDGE);
        UiPaint.rect(context, new Bounds(b.x() + 3, b.centerY(), b.width() - 6, 1), RcTheme.EDGE);
        int x = b.centerX();
        int y = b.centerY();
        int across = 0;
        int along = 0;
        for (int i = 0; i < values.length; i++) {
            if (AxisGroup.isHorizontal(group.axes().get(i))) {
                across = values[i];
                x += Math.round(values[i] * (b.width() / 2F - 4) / ControlSignals.MAX);
            } else {
                along = values[i];
                y -= Math.round(values[i] * (b.height() / 2F - 4) / ControlSignals.MAX);
            }
        }
        boolean moved = across != 0 || along != 0;
        UiPaint.rect(context, new Bounds(x - 2, y - 2, 5, 5), moved ? RcTheme.GREEN : RcTheme.EDGE_LIGHT);
        if (moved) {
            UiPaint.text(context, Integer.toString(across), b.x() + 3, b.bottom() - 10, RcTheme.MUTED);
            String up = Integer.toString(along);
            UiPaint.text(context, up, b.right() - 2 - context.font().width(up), b.y() + 3, RcTheme.MUTED);
        }
    }

    private void triggers(UiContext context, Bounds b) {
        int part = b.width() / values.length;
        for (int i = 0; i < values.length; i++) {
            int room = part - 6;
            int filled = Math.round(values[i] * room / (float) ControlSignals.MAX);
            UiPaint.rect(context, new Bounds(b.x() + i * part + 3, b.bottom() - 6, room, 3), RcTheme.EDGE);
            UiPaint.rect(context, new Bounds(b.x() + i * part + 3, b.bottom() - 6, filled, 3), RcTheme.GREEN);
            UiPaint.text(context, Integer.toString(values[i]), b.x() + i * part + 3, b.y() + 3,
                    values[i] == 0 ? RcTheme.MUTED : RcTheme.GREEN);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        pressed = true;
        pointerX = mouseX;
        pointerY = mouseY;
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (!pressed) {
            return false;
        }
        movedX += mouseX - pointerX;
        movedY += mouseY - pointerY;
        pointerX = mouseX;
        pointerY = mouseY;
        return true;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        boolean was = pressed;
        pressed = false;
        return was;
    }
}
