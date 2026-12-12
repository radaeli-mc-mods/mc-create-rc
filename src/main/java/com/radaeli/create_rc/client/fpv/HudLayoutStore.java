package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.client.ClientConfig;
import com.radaeli.create_rc.fpv.hud.HudLayout;
import com.radaeli.create_rc.fpv.hud.HudLayoutFile;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The player's FPV HUD layout, one for the client: the same in every world, on every server and with any pair of
 * goggles, in {@code config/create_rc-fpv-hud.json} ({@link HudLayoutFile}). Read on first use and written when the
 * editor closes with something changed, so a file that could not be read is only replaced once the player edits.
 */
public final class HudLayoutStore {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.fpv");
    private static final String FILE = "create_rc-fpv-hud.json";

    @Nullable
    private static HudLayout layout;
    /** The layout as the file has it, or as it was when there was none to read. */
    private static HudLayout saved = new HudLayout();

    private HudLayoutStore() {
    }

    /** The layout in use; the editor changes it in place and then {@link #save saves} it. */
    public static HudLayout get() {
        HudLayout current = layout;
        if (current == null) {
            Path path = path();
            boolean first = !Files.exists(path);
            HudLayoutFile.Loaded loaded = HudLayoutFile.load(path, ClientConfig::showReticle);
            if (loaded.problem() != null) {
                LOGGER.warn("Could not use {}; the FPV HUD starts with the default layout: {}", path, loaded.problem());
            }
            current = loaded.layout();
            layout = current;
            saved = current.copy();
            // The reticle leaves the client config once: from here on the file holds it.
            if (first && ClientConfig.SPEC.isLoaded()) {
                write(current);
            }
        }
        return current;
    }

    public static void save() {
        HudLayout current = layout;
        if (current != null && !current.equals(saved)) {
            write(current);
        }
    }

    private static void write(HudLayout current) {
        Path path = path();
        try {
            HudLayoutFile.save(path, current);
            saved = current.copy();
        } catch (IOException failure) {
            LOGGER.warn("Could not save {}", path, failure);
        }
    }

    private static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE);
    }
}
