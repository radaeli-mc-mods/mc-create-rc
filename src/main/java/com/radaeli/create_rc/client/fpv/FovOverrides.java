package com.radaeli.create_rc.client.fpv;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.radaeli.create_rc.fpv.camera.FovSteps;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The player's own field of view for each camera (PRD 9.4): an override of the camera's default, set with the
 * FOV keys while observing, kept on this client only, by camera id, in {@code config/create_rc-camera-fov.json}.
 * The camera's default is untouched, and other players are not affected.
 */
public final class FovOverrides {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.fpv");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE = "create_rc-camera-fov.json";

    private static final Map<UUID, Integer> OVERRIDES = new HashMap<>();
    private static boolean loaded;

    private FovOverrides() {
    }

    @Nullable
    public static Integer get(UUID camera) {
        load();
        return OVERRIDES.get(camera);
    }

    /** Sets the player's field of view for {@code camera}; {@code null} goes back to the camera's default. */
    public static void set(UUID camera, @Nullable Integer fov) {
        load();
        if (fov == null) {
            if (OVERRIDES.remove(camera) == null) {
                return;
            }
        } else {
            Integer previous = OVERRIDES.put(camera, FovSteps.clamp(fov));
            if (previous != null && previous == FovSteps.clamp(fov)) {
                return;
            }
        }
        save();
    }

    private static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE);
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        Path path = path();
        if (!Files.isRegularFile(path)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            JsonObject json = GSON.fromJson(reader, JsonObject.class);
            if (json == null) {
                return;
            }
            json.entrySet().forEach(entry -> {
                try {
                    OVERRIDES.put(UUID.fromString(entry.getKey()), FovSteps.clamp(entry.getValue().getAsInt()));
                } catch (IllegalArgumentException | UnsupportedOperationException | IllegalStateException ignored) {
                    // An entry that is not a camera id and a number is skipped.
                }
            });
        } catch (IOException | JsonParseException failure) {
            LOGGER.warn("Could not read {}; camera field of view overrides start empty", path, failure);
        }
    }

    private static void save() {
        JsonObject json = new JsonObject();
        OVERRIDES.forEach((camera, fov) -> json.addProperty(camera.toString(), fov));
        Path path = path();
        try {
            Files.createDirectories(path.getParent());
            try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                GSON.toJson(json, writer);
            }
        } catch (IOException failure) {
            LOGGER.warn("Could not save {}", path, failure);
        }
    }
}
