package com.radaeli.create_rc.integration.voxy;

import com.radaeli.create_rc.integration.Integrations;
import java.lang.reflect.Field;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps Voxy from building a render system for the FPV remote renderer.
 *
 * <p>Voxy hooks the end of {@code LevelRenderer.allChanged} on every renderer and builds a whole
 * {@code VoxyRenderSystem} for it, which then tries to bind the Iris pipeline already bound by the player's own
 * renderer ({@code Pipeline data already bound}): shaders get turned off and Voxy and Iris reload everything
 * (docs/ANALISE-FPV-MODPACK.md). Voxy's {@code createRenderer} gives up when {@code VoxyConfig.CONFIG.enabled}
 * is false, so the flag is cleared only while the remote renderer receives its level, on the render thread, and
 * put back right after. Read in the bytecode of the NeoForge port voxy 1.1.0.
 *
 * <p>Reflection only, so no Voxy class is referenced; any mismatch turns the gate off with one warning and the
 * remote renderer works as before.
 */
public final class VoxyRemoteGate {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.fpv");
    private static final String CONFIG_CLASS = "me.cortex.voxy.client.config.VoxyConfig";

    private static boolean resolved;
    @Nullable
    private static Field configField;
    @Nullable
    private static Field enabledField;

    private VoxyRemoteGate() {
    }

    /** Runs {@code action} with Voxy's rendering switched off, when Voxy is installed. */
    public static void withoutVoxy(Runnable action) {
        Object config = config();
        if (config == null) {
            action.run();
            return;
        }
        boolean was;
        try {
            was = enabledField.getBoolean(config);
            enabledField.setBoolean(config, false);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            disable(failure);
            action.run();
            return;
        }
        try {
            action.run();
        } finally {
            try {
                enabledField.setBoolean(config, was);
            } catch (ReflectiveOperationException | RuntimeException failure) {
                LOGGER.warn("Could not restore Voxy's rendering flag", failure);
            }
        }
    }

    @Nullable
    private static Object config() {
        if (!resolved) {
            resolved = true;
            if (!Integrations.voxy()) {
                return null;
            }
            try {
                Class<?> type = Class.forName(CONFIG_CLASS);
                configField = type.getField("CONFIG");
                enabledField = type.getField("enabled");
                if (enabledField.getType() != boolean.class) {
                    throw new NoSuchFieldException("enabled is not a boolean");
                }
                LOGGER.info("Voxy found: the FPV remote renderer will not build a Voxy render system");
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                disable(failure);
            }
        }
        if (configField == null || enabledField == null) {
            return null;
        }
        try {
            return configField.get(null);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            disable(failure);
            return null;
        }
    }

    private static void disable(Throwable failure) {
        configField = null;
        enabledField = null;
        LOGGER.warn("Voxy's config could not be reached; the FPV remote renderer may build a Voxy render system",
                failure);
    }
}
