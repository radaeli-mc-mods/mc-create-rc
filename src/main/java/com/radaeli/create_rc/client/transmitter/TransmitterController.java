package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.platform.InputConstants;
import com.radaeli.create_rc.transmitter.TransmitterItem;
import com.radaeli.create_rc.transmitter.TransmitterTier;
import com.radaeli.create_rc.transmitter.Transmitters;
import com.radaeli.create_rc.transmitter.bindings.AxisBinding;
import com.radaeli.create_rc.transmitter.bindings.ButtonBinding;
import com.radaeli.create_rc.transmitter.bindings.TransmitterBindings;
import com.radaeli.create_rc.transmitter.control.AxisDriver;
import com.radaeli.create_rc.transmitter.control.AxisSource;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.ControlSignals;
import com.radaeli.create_rc.transmitter.control.GamepadMath;
import com.radaeli.create_rc.transmitter.control.KeyRef;
import com.radaeli.create_rc.transmitter.control.LearnRules;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryStack;

import java.util.HashSet;
import java.util.Set;

/**
 * Reads what the player does with keyboard, mouse and gamepad while the transmitter is raised and turns it into the
 * input the server maps to frequencies: a button mask and an axis value (-15 to 15) per axis of the tier. The rules
 * live in the pure classes of {@code transmitter/control} ({@link AxisDriver}, {@link GamepadMath},
 * {@link LearnRules}); this only gathers the raw state. Keys are polled each tick and, so that a tap shorter than a
 * tick still counts, also latched from the key events. Client thread only.
 */
public final class TransmitterController {
    private static final int TICK_MS = 50;

    /** Keys and mouse buttons seen going down since the last tick, and the ones the events say are held. */
    private static final Set<Long> LATCHED = new HashSet<>();
    private static final Set<Long> HELD = new HashSet<>();

    private static TransmitterTier tier;
    private static AxisDriver[] drivers = new AxisDriver[0];
    private static boolean[] previousDown = new boolean[0];
    private static long toggled;
    private static long previousMask;
    private static int[] previousDirection = new int[0];
    private static long lastMillis;
    private static double lastMouseX;
    private static double lastMouseY;
    private static boolean mouseSeen;
    private static boolean mouseBound;

    private TransmitterController() {
    }

    /** Whether a bound axis reads the mouse, so the mouse must not also turn the head. */
    public static boolean mouseBound() {
        return mouseBound && TransmitterPoses.ownCaptures();
    }

    /** The key codes the worn transmitter has on its buttons and axes now, for the input class to keep from vanilla. */
    static Set<Integer> usedKeysyms() {
        Minecraft minecraft = Minecraft.getInstance();
        Set<Integer> codes = new HashSet<>();
        if (minecraft.player == null) {
            return codes;
        }
        ItemStack stack = Transmitters.worn(minecraft.player);
        if (!(stack.getItem() instanceof TransmitterItem item)) {
            return codes;
        }
        ControlLayout layout = ControlLayout.of(item.tier());
        TransmitterBindings bindings = TransmitterBindings.of(stack);
        for (ControlLayout.Slot slot : layout.slots()) {
            KeyRef key = bindings.key(layout, slot);
            if (key.type() == KeyRef.KEYSYM && !key.isNone()) {
                codes.add(key.code());
            }
        }
        return codes;
    }

    /* Events, for taps. */

    static void onKey(InputEvent.Key event) {
        if (event.getAction() == GLFW.GLFW_PRESS) {
            LATCHED.add(id(KeyRef.KEYSYM, event.getKey()));
            LATCHED.add(id(KeyRef.SCANCODE, event.getScanCode()));
            HELD.add(id(KeyRef.KEYSYM, event.getKey()));
            HELD.add(id(KeyRef.SCANCODE, event.getScanCode()));
        } else if (event.getAction() == GLFW.GLFW_RELEASE) {
            HELD.remove(id(KeyRef.KEYSYM, event.getKey()));
            HELD.remove(id(KeyRef.SCANCODE, event.getScanCode()));
        }
    }

    static void onMouse(InputEvent.MouseButton.Post event) {
        if (event.getAction() == GLFW.GLFW_PRESS) {
            LATCHED.add(id(KeyRef.MOUSE, event.getButton()));
            HELD.add(id(KeyRef.MOUSE, event.getButton()));
        } else if (event.getAction() == GLFW.GLFW_RELEASE) {
            HELD.remove(id(KeyRef.MOUSE, event.getButton()));
        }
    }

    /** While a bound axis reads the mouse the head stays still: zero sensitivity, no smoothing. */
    static void onTurn(CalculatePlayerTurnEvent event) {
        if (mouseBound()) {
            // Vanilla scales by sensitivity * 0.6 + 0.2, which is 0 at -1/3.
            event.setMouseSensitivity(-1.0 / 3.0);
            event.setCinematicCameraEnabled(false);
        }
    }

    private static long id(int type, int code) {
        return (long) type << 32 | (code & 0xFFFFFFFFL);
    }

    private static boolean down(KeyRef key, long window) {
        if (key == null || key.isNone()) {
            return false;
        }
        long id = id(key.type(), key.code());
        if (key.type() == KeyRef.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.code()) == GLFW.GLFW_PRESS || HELD.contains(id);
        }
        if (key.type() == KeyRef.KEYSYM && InputConstants.isKeyDown(window, key.code())) {
            return true;
        }
        return HELD.contains(id);
    }

    private static boolean pressed(KeyRef key) {
        return key != null && !key.isNone() && LATCHED.contains(id(key.type(), key.code()));
    }

    /* Ticking. */

    /** Every tick, after the game's own input: reads the controls and reports them. */
    static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (!TransmitterPoses.ownCaptures() || minecraft.player == null) {
            reset();
            return;
        }
        ItemStack stack = Transmitters.worn(minecraft.player);
        if (!(stack.getItem() instanceof TransmitterItem item)) {
            reset();
            return;
        }
        ControlLayout layout = ControlLayout.of(item.tier());
        if (tier != item.tier()) {
            reset();
            tier = item.tier();
            drivers = new AxisDriver[layout.axisCount()];
            previousDown = new boolean[layout.buttonCount()];
            previousDirection = new int[layout.axisCount()];
        }
        long now = Util.getMillis();
        int dt = lastMillis == 0 ? TICK_MS : (int) Math.max(1, Math.min(100, now - lastMillis));
        lastMillis = now;
        if (minecraft.screen != null) {
            LATCHED.clear();
            mouseSeen = false;
            for (AxisDriver driver : drivers) {
                if (driver != null) {
                    driver.reset();
                }
            }
            TransmitterPoses.ownInput(0L, new byte[0]);
            return;
        }
        long window = minecraft.getWindow().getWindow();
        TransmitterBindings bindings = TransmitterBindings.of(stack);
        double mouseX = minecraft.mouseHandler.xpos();
        double mouseY = minecraft.mouseHandler.ypos();
        double deltaX = mouseSeen ? mouseX - lastMouseX : 0;
        double deltaY = mouseSeen ? mouseY - lastMouseY : 0;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        mouseSeen = true;

        long mask = 0L;
        byte[] axes = new byte[layout.axisCount()];
        boolean mouse = false;
        try (MemoryStack memory = MemoryStack.stackPush()) {
            GLFWGamepadState pad = gamepad(memory);
            for (ControlLayout.Button button : layout.buttons()) {
                ButtonBinding binding = bindings.button(layout, button.id());
                boolean held = down(binding.key(), window)
                        || pad != null && button.gamepadButton() >= 0 && pad.buttons(button.gamepadButton()) != 0;
                boolean tapped = pressed(binding.key());
                boolean on;
                if (binding.toggle()) {
                    if (tapped || held && !previousDown[button.index()]) {
                        toggled ^= 1L << button.index();
                    }
                    on = ControlSignals.bit(toggled, button.index());
                } else {
                    on = held || tapped;
                }
                previousDown[button.index()] = held;
                mask = ControlSignals.with(mask, button.index(), on);
            }
            for (ControlLayout.Axis axis : layout.axes()) {
                AxisBinding binding = bindings.axis(layout, axis.id());
                if (drivers[axis.index()] == null) {
                    drivers[axis.index()] = new AxisDriver(binding.travel(), binding.sensitivity(), binding.springBack(),
                            binding.springDelayMs());
                }
                AxisDriver driver = drivers[axis.index()];
                driver.configure(binding.travel(), binding.sensitivity(), binding.springBack(), binding.springDelayMs());
                AxisSource source = binding.source();
                int value;
                switch (source.kind()) {
                    case MOUSE_X -> {
                        mouse = true;
                        value = driver.mouse(deltaX, binding.deadZone(), dt);
                    }
                    case MOUSE_Y -> {
                        mouse = true;
                        value = driver.mouse(-deltaY, binding.deadZone(), dt);
                    }
                    case GAMEPAD_AXIS -> {
                        int index = source.gamepadAxis();
                        value = pad == null ? 0 : padValue(pad, index, index >= 4, index == 1 || index == 3, binding);
                        driver.reset();
                    }
                    default -> {
                        KeyRef negative = binding.negativeKey();
                        KeyRef positive = binding.positiveKey();
                        value = driver.keys(down(negative, window), down(positive, window), pressed(negative),
                                pressed(positive), dt);
                        if (pad != null && axis.gamepadAxis() >= 0) {
                            int overlay = padValue(pad, axis.gamepadAxis(), axis.gamepadTrigger(),
                                    axis.gamepadInverted(), binding);
                            if (Math.abs(overlay) > Math.abs(value)) {
                                value = overlay;
                            }
                        }
                    }
                }
                axes[axis.index()] = (byte) binding.travel().clamp(ControlSignals.clampAxis(value));
            }
        }
        mouseBound = mouse;
        LATCHED.clear();

        if (TransmitterLearnMode.active()) {
            learn(layout, mask, axes);
            TransmitterPoses.ownInput(0L, new byte[0]);
            return;
        }
        previousMask = mask;
        TransmitterPoses.ownInput(mask, axes);
    }

    /** Learn mode: the first new button or axis past half its travel names the slot. */
    private static void learn(ControlLayout layout, long mask, byte[] axes) {
        int fresh = LearnRules.newButton(previousMask, mask);
        previousMask = mask;
        if (fresh >= 0 && fresh < layout.buttonCount()) {
            TransmitterLearnMode.learn(layout.buttons().get(fresh).id());
        }
        for (ControlLayout.Axis axis : layout.axes()) {
            int direction = LearnRules.direction(axes[axis.index()]);
            if (direction != 0 && direction != previousDirection[axis.index()]) {
                TransmitterLearnMode.learn(axis.id() + (direction > 0 ? "+" : "-"));
            }
            previousDirection[axis.index()] = direction;
        }
    }

    private static int padValue(GLFWGamepadState pad, int axisIndex, boolean trigger, boolean inverted,
                                AxisBinding binding) {
        float raw = pad.axes(axisIndex);
        if (trigger) {
            raw = GamepadMath.trigger(raw);
        } else if (inverted) {
            raw = -raw;
        }
        return GamepadMath.value(raw, binding.deadZone(), binding.sensitivity(), binding.travel());
    }

    /** The first gamepad's state, or {@code null} when none is plugged in. */
    @Nullable
    private static GLFWGamepadState gamepad(MemoryStack memory) {
        for (int jid = GLFW.GLFW_JOYSTICK_1; jid <= GLFW.GLFW_JOYSTICK_LAST; jid++) {
            if (GLFW.glfwJoystickIsGamepad(jid)) {
                GLFWGamepadState state = GLFWGamepadState.malloc(memory);
                if (GLFW.glfwGetGamepadState(jid, state)) {
                    return state;
                }
            }
        }
        return null;
    }

    private static void reset() {
        for (AxisDriver driver : drivers) {
            if (driver != null) {
                driver.reset();
            }
        }
        toggled = 0L;
        previousMask = 0L;
        lastMillis = 0L;
        mouseSeen = false;
        mouseBound = false;
        LATCHED.clear();
        tier = null;
        previousDown = new boolean[0];
        previousDirection = new int[0];
        drivers = new AxisDriver[0];
    }

    static void clear() {
        reset();
        HELD.clear();
    }
}
