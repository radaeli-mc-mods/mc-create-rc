package com.radaeli.create_rc.fpv.camera;

import com.radaeli.create_rc.loading.LoadedBlocks;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The server index of FPV cameras. It lives in memory only and is rebuilt from the block entities as they
 * load; the block is the source of truth (identity, field of view, link), so nothing is saved here. The index
 * stores only where each camera was last seen. Every query reads the block entity again, so what it returns
 * is current, and an entry whose block no longer carries that identity is dropped on the spot.
 *
 * <p>Block entities are judged at the end of the tick in which they load, because Sable applies the NBT of a
 * moved block after placing it. A block whose identity is already live at another position is a copy (pick
 * block, schematic) and gets a new one. Moves need no bracketing: the old block entity is removed, which
 * unregisters it, and the new one registers itself.
 */
public final class CameraRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.camera");

    /** The radius within which a static camera may be linked to a static RCU (ARQUITETURA D04). */
    public static final int STATIC_LINK_RANGE = 32;

    /**
     * A camera as the server knows it.
     *
     * @param sublevel  the sublevel holding the camera, or {@code null} for a static camera
     * @param pos       block position; plot coordinates for a camera on a sublevel
     * @param facing    the direction away from the camera's base
     * @param heading   where a camera facing up or down looks once its head is level
     * @param pitch     the pitch of its head, in degrees ({@link CameraAngle#pitch})
     * @param linkedRcu the static RCU a static camera is linked to, if any
     */
    public record CameraRef(UUID id, ResourceKey<Level> dimension, @Nullable UUID sublevel, BlockPos pos,
                            Direction facing, Direction heading, int pitch, float fov, @Nullable UUID linkedRcu) {
        /** Where the head looks, relative to what holds the camera. */
        public Quaterniond view() {
            return CameraPose.viewRotation(FpvCameraBlock.mount(facing, heading), pitch);
        }
    }

    private record Place(ResourceKey<Level> dimension, BlockPos pos) {
    }

    private static final Map<UUID, Place> TRACKED = new HashMap<>();
    private static final Set<Place> PENDING = new LinkedHashSet<>();

    private CameraRegistry() {
    }

    /**
     * The cameras of an installation, in a stable order (by camera id). Only cameras that exist right now:
     * their chunk is loaded and the block there still carries the identity.
     *
     * <p>An installation on a sublevel gets every camera on that sublevel. A static installation gets the
     * static cameras linked to it that are in its dimension and within {@link #STATIC_LINK_RANGE} blocks.
     */
    public static List<CameraRef> camerasOf(MinecraftServer server, RcuEntry entry) {
        CameraSelection.Installation installation = new CameraSelection.Installation(entry.id(),
                entry.location().dimension(), entry.sublevelId(),
                entry.location().x(), entry.location().y(), entry.location().z());
        List<CameraRef> all = all(server);
        List<CameraSelection.Camera> candidates = new ArrayList<>(all.size());
        Map<UUID, CameraRef> byId = new HashMap<>();
        for (CameraRef ref : all) {
            byId.put(ref.id(), ref);
            candidates.add(toSelection(server, ref));
        }
        List<CameraRef> result = new ArrayList<>();
        for (CameraSelection.Camera camera : CameraSelection.select(installation, candidates, STATIC_LINK_RANGE)) {
            result.add(byId.get(camera.id()));
        }
        return List.copyOf(result);
    }

    public static Optional<CameraRef> find(MinecraftServer server, UUID cameraId) {
        Place place = TRACKED.get(cameraId);
        if (place == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(resolve(server, cameraId, place));
    }

    /** Every camera that exists right now, sorted by id. */
    public static List<CameraRef> all(MinecraftServer server) {
        List<CameraRef> refs = new ArrayList<>(TRACKED.size());
        for (Iterator<Map.Entry<UUID, Place>> it = TRACKED.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Place> tracked = it.next();
            ServerLevel level = server.getLevel(tracked.getValue().dimension());
            if (level == null) {
                it.remove();
                continue;
            }
            if (!LoadedBlocks.isLoaded(level, tracked.getValue().pos())) {
                continue;
            }
            CameraRef ref = read(level, tracked.getKey(), tracked.getValue().pos());
            if (ref == null) {
                it.remove();
            } else {
                refs.add(ref);
            }
        }
        refs.sort(Comparator.comparing(CameraRef::id));
        return List.copyOf(refs);
    }

    public static void onServerStopping() {
        TRACKED.clear();
        PENDING.clear();
    }

    /** Test and diagnostics: how many cameras are indexed (loaded or not, not yet validated). */
    public static int trackedCount() {
        return TRACKED.size();
    }

    /** The camera block entity at {@code pos}, if it is a loaded camera. */
    @Nullable
    public static FpvCameraBlockEntity cameraAt(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof FpvCameraBlockEntity camera ? camera : null;
    }

    static void scheduleCheck(ServerLevel level, BlockPos pos) {
        PENDING.add(new Place(level.dimension(), pos.immutable()));
    }

    static void onBlockEntityRemoved(ServerLevel level, BlockPos pos, @Nullable UUID id) {
        PENDING.remove(new Place(level.dimension(), pos));
        if (id == null) {
            return;
        }
        // Only the block that is registered may unregister; a removed copy must not take the original along.
        Place place = TRACKED.get(id);
        if (place != null && place.dimension().equals(level.dimension()) && place.pos().equals(pos)) {
            TRACKED.remove(id);
        }
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        List<Place> batch = List.copyOf(PENDING);
        PENDING.clear();
        for (Place place : batch) {
            ServerLevel level = server.getLevel(place.dimension());
            if (level != null && level.isLoaded(place.pos())) {
                reconcile(server, level, place.pos());
            }
        }
    }

    private static void reconcile(MinecraftServer server, ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof FpvCameraBlockEntity camera) || camera.isRemoved()) {
            return;
        }
        Place here = new Place(level.dimension(), pos.immutable());
        UUID id = camera.cameraId();
        if (id == null) {
            mint(camera, here, "placed");
            return;
        }
        Place known = TRACKED.get(id);
        if (known != null && !known.equals(here)) {
            ServerLevel other = server.getLevel(known.dimension());
            boolean liveElsewhere = other != null && other.isLoaded(known.pos())
                    && other.getBlockEntity(known.pos()) instanceof FpvCameraBlockEntity twin
                    && !twin.isRemoved() && id.equals(twin.cameraId());
            if (liveElsewhere) {
                mint(camera, here, "copied");
                return;
            }
        }
        if (!here.equals(known)) {
            TRACKED.put(id, here);
            LOGGER.debug("Camera {} registered at {} {}", id, level.dimension().location(), pos);
        }
    }

    private static void mint(FpvCameraBlockEntity camera, Place here, String reason) {
        UUID id = UUID.randomUUID();
        camera.setCameraId(id);
        TRACKED.put(id, here);
        LOGGER.info("Camera {} {} at {} {}", id, reason, here.dimension().location(), here.pos());
    }

    @Nullable
    private static CameraRef resolve(MinecraftServer server, UUID id, Place place) {
        ServerLevel level = server.getLevel(place.dimension());
        if (level == null) {
            TRACKED.remove(id);
            return null;
        }
        if (!LoadedBlocks.isLoaded(level, place.pos())) {
            return null;
        }
        CameraRef ref = read(level, id, place.pos());
        if (ref == null) {
            TRACKED.remove(id);
        }
        return ref;
    }

    /** Reads the camera from its block entity, or {@code null} if the block there no longer carries {@code id}. */
    @Nullable
    private static CameraRef read(ServerLevel level, UUID id, BlockPos pos) {
        // Open views read every tracked camera each tick: that must not keep any of their chunks loaded.
        if (!(LoadedBlocks.entity(level, pos) instanceof FpvCameraBlockEntity camera) || camera.isRemoved()
                || !id.equals(camera.cameraId()) || !(camera.getBlockState().getBlock() instanceof FpvCameraBlock)) {
            return null;
        }
        SubLevel containing = Sable.HELPER.getContaining(level, pos);
        UUID sublevel = containing == null ? null : containing.getUniqueId();
        return new CameraRef(id, level.dimension(), sublevel, pos.immutable(),
                camera.getBlockState().getValue(FpvCameraBlock.FACING), camera.getBlockState().getValue(FpvCameraBlock.HEADING),
                camera.pitch(), camera.fov(), camera.linkedRcu());
    }

    private static CameraSelection.Camera toSelection(MinecraftServer server, CameraRef ref) {
        // A camera linked to an RCU that was merged since belongs to the one that took its place.
        return new CameraSelection.Camera(ref.id(), ref.dimension().location().toString(), ref.sublevel(),
                ref.pos().getX(), ref.pos().getY(), ref.pos().getZ(), RcuRegistry.resolve(server, ref.linkedRcu()));
    }
}
