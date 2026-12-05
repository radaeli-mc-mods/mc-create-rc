package com.radaeli.create_rc.fpv.camera;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Which cameras belong to an installation, over plain data so that it needs no running game. The rules:
 * an installation on a sublevel owns every camera on that sublevel; a static installation owns the static
 * cameras linked to it, in the same dimension, within {@link CameraRegistry#STATIC_LINK_RANGE} blocks.
 * The result is ordered by camera id, which is the order a player cycles through them in.
 */
public final class CameraSelection {
    /** A camera reduced to what selection needs. {@code sublevel} is {@code null} for a static camera. */
    public record Camera(UUID id, String dimension, UUID sublevel, int x, int y, int z, UUID linkedRcu) {
        public Camera {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(dimension, "dimension");
        }
    }

    /** An installation reduced to what selection needs. {@code sublevel} is {@code null} when it is static. */
    public record Installation(UUID id, String dimension, UUID sublevel, int x, int y, int z) {
        public Installation {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(dimension, "dimension");
        }
    }

    public static final Comparator<UUID> BY_ID = Comparator.naturalOrder();

    private CameraSelection() {
    }

    /** Whether the two block centres are at most {@code range} blocks apart (Euclidean). */
    public static boolean withinRange(int ax, int ay, int az, int bx, int by, int bz, int range) {
        long dx = ax - bx;
        long dy = ay - by;
        long dz = az - bz;
        return dx * dx + dy * dy + dz * dz <= (long) range * range;
    }

    public static boolean belongsTo(Installation installation, Camera camera, int staticRange) {
        if (installation.sublevel() != null) {
            return installation.sublevel().equals(camera.sublevel())
                    && installation.dimension().equals(camera.dimension());
        }
        return camera.sublevel() == null
                && installation.id().equals(camera.linkedRcu())
                && installation.dimension().equals(camera.dimension())
                && withinRange(camera.x(), camera.y(), camera.z(),
                installation.x(), installation.y(), installation.z(), staticRange);
    }

    /** The cameras of {@code installation} among {@code candidates}, sorted by camera id. */
    public static List<Camera> select(Installation installation, List<Camera> candidates, int staticRange) {
        return candidates.stream()
                .filter(camera -> belongsTo(installation, camera, staticRange))
                .sorted(Comparator.comparing(Camera::id, BY_ID))
                .toList();
    }
}
