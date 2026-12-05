package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** The FPV key (PRD 10.2): turns FPV on and off. Configurable in the controls screen. */
public final class FpvKeys {
    public static final String CATEGORY = "key.categories.create_rc";

    public static final KeyMapping TOGGLE = new KeyMapping("key.create_rc.fpv_toggle", KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, CATEGORY);

    private FpvKeys() {
    }

    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
    }
}
