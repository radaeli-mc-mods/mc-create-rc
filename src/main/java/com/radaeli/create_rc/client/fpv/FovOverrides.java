package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.fpv.camera.FovSteps;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The player's own field of view for each camera (PRD 9.4), set with the FOV keys while observing. It lasts as long as
 * the FPV session: going to another camera and back keeps it, and a new session starts every camera from the field of
 * view set on its block. Kept on this client only, so other players are not affected.
 */
public final class FovOverrides {
    private static final Map<UUID, Integer> OVERRIDES = new HashMap<>();

    private FovOverrides() {
    }

    @Nullable
    public static Integer get(UUID camera) {
        return OVERRIDES.get(camera);
    }

    /** Sets the player's field of view for {@code camera}; {@code null} goes back to the camera's own. */
    public static void set(UUID camera, @Nullable Integer fov) {
        if (fov == null) {
            OVERRIDES.remove(camera);
        } else {
            OVERRIDES.put(camera, FovSteps.clamp(fov));
        }
    }

    /** The FPV session is over, or another one started. */
    static void clear() {
        OVERRIDES.clear();
    }
}
