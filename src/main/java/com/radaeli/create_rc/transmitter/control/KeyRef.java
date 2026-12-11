package com.radaeli.create_rc.transmitter.control;

/**
 * A key or mouse button as the bindings store it: the kind of code and the code itself, the same pair Minecraft's
 * {@code InputConstants.Key} holds (type 0 is a GLFW key code, 1 a scancode, 2 a mouse button). Kept as plain
 * integers so the rules around bindings stay free of Minecraft classes; the client turns it into the real key.
 *
 * @param type {@link #KEYSYM}, {@link #SCANCODE} or {@link #MOUSE}
 * @param code the GLFW code, or a negative number for no key
 */
public record KeyRef(int type, int code) {
    public static final int KEYSYM = 0;
    public static final int SCANCODE = 1;
    public static final int MOUSE = 2;

    /** No key: the slot has none, and the player may still drive it from a gamepad. */
    public static final KeyRef NONE = new KeyRef(KEYSYM, -1);

    public static KeyRef key(int glfwKey) {
        return glfwKey < 0 ? NONE : new KeyRef(KEYSYM, glfwKey);
    }

    public static KeyRef mouse(int button) {
        return new KeyRef(MOUSE, button);
    }

    public boolean isNone() {
        return code < 0;
    }

    /** The same key, or {@link #NONE} when {@code type} is not one this mod knows. */
    public KeyRef sane() {
        return code < 0 || type < KEYSYM || type > MOUSE ? NONE : this;
    }
}
