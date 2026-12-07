package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * The FPV keys, all configurable in the controls screen: turning FPV on and off (PRD 10.2), switching camera
 * (PRD 9.5) and the player's own field of view for the camera they observe (PRD 9.4). None of them is bound by
 * vanilla or by the Linked Controller, which uses the movement, jump and sneak keys.
 */
public final class FpvKeys {
    public static final String CATEGORY = "key.categories.create_rc";

    public static final KeyMapping TOGGLE = key("fpv_toggle", GLFW.GLFW_KEY_O);
    public static final KeyMapping CAMERA_PREVIOUS = key("camera_previous", GLFW.GLFW_KEY_LEFT);
    public static final KeyMapping CAMERA_NEXT = key("camera_next", GLFW.GLFW_KEY_RIGHT);
    public static final KeyMapping FOV_DECREASE = key("fov_decrease", GLFW.GLFW_KEY_MINUS);
    public static final KeyMapping FOV_INCREASE = key("fov_increase", GLFW.GLFW_KEY_EQUAL);
    public static final KeyMapping FOV_RESET = key("fov_reset", GLFW.GLFW_KEY_0);

    private FpvKeys() {
    }

    private static KeyMapping key(String name, int key) {
        return new KeyMapping("key.create_rc." + name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, key,
                CATEGORY);
    }

    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
        event.register(CAMERA_PREVIOUS);
        event.register(CAMERA_NEXT);
        event.register(FOV_DECREASE);
        event.register(FOV_INCREASE);
        event.register(FOV_RESET);
    }
}
