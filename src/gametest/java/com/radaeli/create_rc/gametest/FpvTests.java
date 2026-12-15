package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.camera.CameraRegistry;
import com.radaeli.create_rc.fpv.island.FpvIslands;
import com.radaeli.create_rc.fpv.island.UnionTrackingView;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlock;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlockEntity;
import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.InterruptCause;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import com.radaeli.create_rc.loading.LoadingConfig;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * FPV sessions through the diagnostic path of phase 5: opening, the stream on the server, camera replacement,
 * interruption and reconnection, and the release of everything on exit. The client side (remote level, virtual
 * camera) cannot run in a GameTest; these tests check what the server streams and keeps.
 *
 * <p>The observers are fake players: nothing they are sent arrives anywhere, so the tests read the tracker's own
 * counters. They also send no heartbeats, so each test sends them every tick.
 */
@PrefixGameTestTemplate(false)
public final class FpvTests {
    private static final String TEMPLATE = "empty";

    private static void placeCamera(ServerLevel level, BlockPos pos, Direction facing) {
        level.setBlock(pos, ModContent.FPV_CAMERA.get().defaultBlockState().setValue(FpvCameraBlock.FACING, facing), 3);
    }

    @Nullable
    private static UUID cameraId(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof FpvCameraBlockEntity camera ? camera.cameraId() : null;
    }

    private static void link(ServerLevel level, BlockPos camera, UUID rcu) {
        check(level.getBlockEntity(camera) instanceof FpvCameraBlockEntity, "no camera at " + camera);
        ((FpvCameraBlockEntity) level.getBlockEntity(camera)).setLinkedRcu(rcu);
    }

    @Nullable
    private static Session sessionOf(ServerPlayer player) {
        return SessionRegistry.fpv().sessions().stream()
                .filter(session -> session.intent().playerId().equals(player.getUUID()))
                .findFirst()
                .orElse(null);
    }

    private static void heartbeat(MinecraftServer server, ServerPlayer player) {
        FpvService.heartbeat(server, player);
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "fpv_static_view", timeoutTicks = 400)
    public static void aDiagnosticViewOfAStaticInstallationStreamsWithoutLoadingAndReleasesOnStop(GameTestHelper helper) {
        RcuScene.releaseAll();
        LoadingConfig.override("fpvLocalView", false); // this test is about the stream
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3000, 100, 5000);
        BlockPos rcuPos = origin;
        BlockPos cameraPos = origin.offset(4, 0, 0);
        RcuScene.force(level, origin, 1);
        ServerPlayer observer = RcuScene.placer(level);
        observer.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 600.5);
        UUID[] ids = new UUID[2];
        Session[] session = new Session[1];
        helper.onEachTick(() -> heartbeat(server, observer));

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.placeUnit(level, rcuPos, observer);
                    placeCamera(level, cameraPos, Direction.NORTH);
                })
                .thenWaitUntil(() -> {
                    ids[0] = RcuScene.unitId(level, rcuPos);
                    ids[1] = cameraId(level, cameraPos);
                    check(ids[0] != null && ids[1] != null, "identities not assigned yet");
                })
                .thenExecute(() -> {
                    // Without goggles worn, only the diagnostic path may open an FPV session.
                    check(FpvService.start(server, observer, ids[0], null, false)
                                    == SessionService.Outcome.NO_GOGGLES,
                            "an ordinary FPV session opened without equipment");
                    check(FpvService.start(server, observer, ids[0], null, true) == SessionService.Outcome.NO_CAMERA,
                            "a static RCU with no linked camera must refuse with NO_CAMERA");
                    check(sessionOf(observer) == null, "a refused start left a session");
                    link(level, cameraPos, ids[0]);
                    SessionService.Outcome opened = FpvService.start(server, observer, ids[0], null, true);
                    check(opened == SessionService.Outcome.OPENED, "the diagnostic view did not open: " + opened);
                    session[0] = sessionOf(observer);
                    check(session[0] != null && session[0].state() == SessionState.ACTIVE,
                            "a ready installation must be active at once");
                    check(RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "the stream did not open");
                    check(ids[1].equals(FpvService.selectedCamera(session[0].id()).orElse(null)),
                            "the session does not observe the only camera");
                })
                .thenExecuteAfter(20, () -> {
                    UUID id = session[0].id();
                    check(session[0].state() == SessionState.ACTIVE, "the view ended: " + session[0].closeReason());
                    check(RemoteViewTracker.INSTANCE.sentChunks(id) > 0, "no chunk was streamed around the camera");
                    check(RemoteViewTracker.INSTANCE.viewTicketCount() == 0,
                            "a static installation must not load chunks for the view");
                    check(RemoteViewTracker.INSTANCE.viewerCount() == 1, "the tracker does not count one viewer");
                    FpvService.stop(observer);
                    check(session[0].state() == SessionState.CLOSED
                            && session[0].closeReason().orElse(null) == CloseReason.VOLUNTARY, "stop did not close it");
                    check(!RemoteViewTracker.INSTANCE.isOpen(id), "the stream stayed open after stop");
                    check(RemoteViewTracker.INSTANCE.viewerCount() == 0, "a viewer was left in the tracker");
                    check(FpvService.selectedCamera(id).isEmpty(), "the camera selection outlived the session");
                })
                .thenExecute(() -> {
                    // Entering again works the same way.
                    check(FpvService.start(server, observer, ids[0], null, true) == SessionService.Outcome.OPENED,
                            "the second view did not open");
                    check(RemoteViewTracker.INSTANCE.isOpen(sessionOf(observer).id()), "the second stream did not open");
                })
                .thenExecute(() -> {
                    RcuScene.releaseAll();
                    check(RemoteViewTracker.INSTANCE.viewerCount() == 0, "closing every session left a viewer");
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "fpv_camera_loss", timeoutTicks = 600)
    public static void aLostCameraIsReplacedThenTheSessionWaitsAndComesBack(GameTestHelper helper) {
        RcuScene.releaseAll();
        LoadingConfig.override("fpvLocalView", false); // this test is about the stream
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3040, 100, 5000);
        BlockPos rcuPos = origin;
        BlockPos first = origin.offset(3, 0, 0);
        BlockPos second = origin.offset(-3, 0, 0);
        RcuScene.force(level, origin, 1);
        ServerPlayer observer = RcuScene.placer(level);
        observer.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 600.5);
        UUID[] ids = new UUID[3];
        Session[] session = new Session[1];
        UUID[] shown = new UUID[1];
        helper.onEachTick(() -> heartbeat(server, observer));

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.placeUnit(level, rcuPos, observer);
                    placeCamera(level, first, Direction.EAST);
                    placeCamera(level, second, Direction.WEST);
                })
                .thenWaitUntil(() -> {
                    ids[0] = RcuScene.unitId(level, rcuPos);
                    ids[1] = cameraId(level, first);
                    ids[2] = cameraId(level, second);
                    check(ids[0] != null && ids[1] != null && ids[2] != null, "identities not assigned yet");
                })
                .thenExecute(() -> {
                    link(level, first, ids[0]);
                    link(level, second, ids[0]);
                    List<CameraRegistry.CameraRef> cameras =
                            CameraRegistry.camerasOf(server, RcuScene.entry(level, ids[0]));
                    check(cameras.size() == 2, "both cameras must belong to the RCU, got " + cameras.size());
                    // Index 1 in the stable order: the camera with the larger id.
                    check(FpvService.start(server, observer, ids[0], 1, true) == SessionService.Outcome.OPENED,
                            "the view did not open");
                    session[0] = sessionOf(observer);
                    shown[0] = FpvService.selectedCamera(session[0].id()).orElse(null);
                    check(cameras.get(1).id().equals(shown[0]), "index 1 did not select the second camera");
                })
                .thenExecute(() -> {
                    BlockPos shownPos = shown[0].equals(ids[1]) ? first : second;
                    level.setBlock(shownPos, Blocks.AIR.defaultBlockState(), 3);
                })
                .thenExecuteAfter(2, () -> {
                    check(session[0].state() == SessionState.ACTIVE, "losing one of two cameras must not interrupt");
                    UUID now = FpvService.selectedCamera(session[0].id()).orElse(null);
                    UUID other = shown[0].equals(ids[1]) ? ids[2] : ids[1];
                    check(other.equals(now), "the remaining camera did not take over");
                    level.setBlock(shown[0].equals(ids[1]) ? second : first, Blocks.AIR.defaultBlockState(), 3);
                })
                .thenExecuteAfter(2, () -> {
                    check(session[0].state() == SessionState.INTERRUPTED
                                    && session[0].interruptCause().orElse(null) == InterruptCause.CAMERA_UNAVAILABLE,
                            "with no camera left the session must wait as CAMERA_UNAVAILABLE, was " + session[0].state());
                    check(!RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "the stream stayed open while interrupted");
                    placeCamera(level, first, Direction.EAST);
                })
                .thenWaitUntil(() -> check(cameraId(level, first) != null, "the new camera has no id yet"))
                .thenExecute(() -> link(level, first, ids[0]))
                .thenWaitUntil(() -> check(session[0].state() == SessionState.ACTIVE,
                        "the session did not come back with the new camera"))
                .thenExecute(() -> {
                    check(RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "the stream did not reopen");
                    check(cameraId(level, first).equals(FpvService.selectedCamera(session[0].id()).orElse(null)),
                            "the new camera is not the one observed");
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "fpv_sublevel_view", timeoutTicks = 600)
    public static void aViewOfAVehicleFollowsItsSublevelAndEndsWhenTheRcuIsDestroyed(GameTestHelper helper) {
        RcuScene.releaseAll();
        LoadingConfig.override("fpvLocalView", false); // this test is about the stream
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3080, 100, 5000);
        BlockPos rcuPos = origin.above();
        BlockPos cameraPos = origin.offset(1, 1, 0);
        RcuScene.force(level, origin, 1);
        ServerPlayer observer = RcuScene.placer(level);
        observer.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 600.5);
        UUID[] ids = new UUID[2];
        Session[] session = new Session[1];
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];
        helper.onEachTick(() -> heartbeat(server, observer));

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.placeUnit(level, rcuPos, observer);
                    level.setBlock(origin.offset(1, 0, 0), Blocks.STONE.defaultBlockState(), 3);
                    placeCamera(level, cameraPos, Direction.SOUTH);
                })
                .thenWaitUntil(() -> {
                    ids[0] = RcuScene.unitId(level, rcuPos);
                    ids[1] = cameraId(level, cameraPos);
                    check(ids[0] != null && ids[1] != null, "identities not assigned yet");
                })
                .thenExecuteAfter(5, () -> vehicle[0] = RcuScene.assembleWith(level, origin, List.of(cameraPos)))
                .thenWaitUntil(() -> {
                    var entry = RcuScene.entry(level, ids[0]);
                    check(entry != null && vehicle[0].sublevelId().equals(entry.sublevelId()), "the RCU is not on the vehicle yet");
                    check(CameraRegistry.camerasOf(server, entry).size() == 1, "the vehicle camera is not found yet");
                })
                .thenExecute(() -> {
                    check(FpvService.start(server, observer, ids[0], null, true) == SessionService.Outcome.OPENED,
                            "the view of the vehicle did not open");
                    session[0] = sessionOf(observer);
                })
                .thenWaitUntil(() -> check(session[0].state() == SessionState.ACTIVE, "the view is not active yet"))
                .thenWaitUntil(() -> {
                    UUID id = session[0].id();
                    check(RemoteViewTracker.INSTANCE.trackedSublevels(id) >= 1, "the vehicle's sublevel is not streamed");
                    check(RemoteViewTracker.INSTANCE.sentChunks(id) > 0, "no world chunk was streamed");
                    check(RemoteViewTracker.INSTANCE.viewTicketCount() == 1,
                            "a camera on a sublevel keeps one view ticket, had " + RemoteViewTracker.INSTANCE.viewTicketCount());
                })
                .thenExecute(() -> level.setBlock(vehicle[0].inPlot(rcuPos), Blocks.AIR.defaultBlockState(), 3))
                .thenWaitUntil(() -> check(session[0].state() == SessionState.CLOSED, "the view did not end"))
                .thenExecute(() -> {
                    check(session[0].closeReason().orElse(null) == CloseReason.RCU_DESTROYED,
                            "closed for " + session[0].closeReason().orElse(null));
                    check(!RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "the stream outlived the RCU");
                    check(RemoteViewTracker.INSTANCE.viewTicketCount() == 0, "the view ticket was not released");
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    /**
     * A camera in the player's dimension within {@code fpv.localViewMaxDistance} of their chunk opens no stream and
     * the view is local, with an island around the camera; past the limit the view switches to the stream and the
     * island lingers a little, then goes; coming back inside switches again, and the config switch turns the local
     * path off.
     */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "fpv_local_view", timeoutTicks = 600)
    public static void aCameraWithinTheLimitIsLocalAndSwitchesWithHysteresis(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(7000, 100, 9000);
        BlockPos cameraPos = origin.offset(4, 0, 0);
        RcuScene.force(level, origin, 1);
        ServerPlayer observer = RcuScene.placer(level);
        observer.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 2.5);
        UUID[] ids = new UUID[2];
        Session[] session = new Session[1];
        helper.onEachTick(() -> heartbeat(server, observer));

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.placeUnit(level, origin, observer);
                    placeCamera(level, cameraPos, Direction.NORTH);
                })
                .thenWaitUntil(() -> {
                    ids[0] = RcuScene.unitId(level, origin);
                    ids[1] = cameraId(level, cameraPos);
                    check(ids[0] != null && ids[1] != null, "identities not assigned yet");
                })
                .thenExecute(() -> {
                    link(level, cameraPos, ids[0]);
                    check(FpvService.start(server, observer, ids[0], null, true) == SessionService.Outcome.OPENED,
                            "the view did not open");
                    session[0] = sessionOf(observer);
                    check(session[0].state() == SessionState.ACTIVE, "the view is not active");
                    check(FpvService.isLocalView(session[0].id()), "a camera next to the player is not local");
                    check(!RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "a local view opened a stream");
                    check(RemoteViewTracker.INSTANCE.viewerCount() == 0, "a local view left a viewer");
                    check(FpvIslands.of(observer.getUUID()) != null, "a local view opened no island");
                    check(FpvIslands.ticketCount() == 0, "a static camera's island loaded chunks");
                })
                .thenExecuteAfter(5, () -> {
                    check(session[0].state() == SessionState.ACTIVE, "the local view ended: " + session[0].closeReason());
                    check(FpvService.isLocalView(session[0].id()), "the local view did not hold");
                    check(!RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "the stream opened by itself");
                    // The player goes past the limit: 300 chunks away.
                    observer.setPos(origin.getX() + 0.5 + 16 * 300, origin.getY(), origin.getZ() + 2.5);
                })
                .thenExecuteAfter(3, () -> {
                    check(session[0].state() == SessionState.ACTIVE, "the view ended: " + session[0].closeReason());
                    check(!FpvService.isLocalView(session[0].id()), "a camera past the limit stayed local");
                    check(RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "leaving the limit did not open the stream");
                    check(FpvIslands.of(observer.getUUID()) != null, "the island did not linger behind the switch");
                })
                .thenWaitUntil(() -> check(FpvIslands.of(observer.getUUID()) == null, "the island never went"))
                .thenExecute(() -> {
                    check(FpvIslands.isEmpty(), "an island is left");
                    observer.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 2.5);
                })
                .thenExecuteAfter(3, () -> {
                    check(FpvService.isLocalView(session[0].id()), "coming back inside did not switch to local");
                    check(!RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "the stream stayed open in local mode");
                    check(FpvIslands.of(observer.getUUID()) != null, "coming back opened no island");
                    LoadingConfig.override("fpvLocalView", false);
                })
                .thenExecuteAfter(3, () -> {
                    check(!FpvService.isLocalView(session[0].id()), "the switch did not turn the local path off");
                    check(RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "the stream did not open with the switch off");
                    FpvService.stop(observer);
                    check(!FpvService.isLocalView(session[0].id()), "the mode outlived the session");
                    check(FpvIslands.of(observer.getUUID()) == null, "the island outlived the session");
                })
                .thenExecute(() -> {
                    LoadingConfig.clearOverrides();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    /**
     * A camera far from its observer, in the same dimension, is local: the player's tracking view becomes the union
     * of the circle around the body and the island around the camera, whose chunks the player's chunk sender is
     * asked to send, and the body's view is restored when the view ends.
     */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "fpv_island_view", timeoutTicks = 400)
    public static void aDistantCameraAddsItsIslandToThePlayersTrackingView(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(5000, 100, 11000);
        BlockPos cameraPos = origin.offset(4, 0, 0);
        RcuScene.force(level, origin, 2);
        ServerPlayer observer = RcuScene.placer(level);
        BlockPos bodyPos = origin.offset(16 * 120, 0, 0);
        observer.setPos(bodyPos.getX() + 0.5, bodyPos.getY(), bodyPos.getZ() + 0.5);
        ChunkPos body = observer.chunkPosition();
        ChunkPos camera = new ChunkPos(cameraPos);
        UUID[] ids = new UUID[2];
        Session[] session = new Session[1];
        helper.onEachTick(() -> heartbeat(server, observer));

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.placeUnit(level, origin, observer);
                    placeCamera(level, cameraPos, Direction.NORTH);
                    observer.setChunkTrackingView(ChunkTrackingView.of(body, 8));
                })
                .thenWaitUntil(() -> {
                    ids[0] = RcuScene.unitId(level, origin);
                    ids[1] = cameraId(level, cameraPos);
                    check(ids[0] != null && ids[1] != null, "identities not assigned yet");
                })
                .thenExecute(() -> {
                    link(level, cameraPos, ids[0]);
                    check(FpvService.start(server, observer, ids[0], null, true) == SessionService.Outcome.OPENED,
                            "the view did not open");
                    session[0] = sessionOf(observer);
                    check(FpvService.isLocalView(session[0].id()), "a camera 120 chunks away is not local");
                    FpvIslands.Island island = FpvIslands.of(observer.getUUID());
                    check(island != null, "no island");
                    check(island.area().center().equals(camera), "the island is not centred on the camera");
                    check(observer.getChunkTrackingView() instanceof UnionTrackingView,
                            "the player's view is " + observer.getChunkTrackingView());
                    ChunkTrackingView view = observer.getChunkTrackingView();
                    check(view.contains(camera.x, camera.z), "the camera's chunk is not tracked");
                    check(view.contains(body.x, body.z), "the body's chunk is not tracked");
                    check(!view.contains((body.x + camera.x) / 2, camera.z), "the gap between them is tracked");
                    check(observer.connection.chunkSender.isPending(camera.toLong()),
                            "the camera's chunk was not marked to be sent");
                    int[] chunks = {0};
                    view.forEach(pos -> chunks[0]++);
                    check(chunks[0] > count(((UnionTrackingView) view).body()),
                            "the union holds no more than the body");
                    check(!RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "a local view opened a stream");
                })
                .thenExecuteAfter(3, () -> {
                    check(observer.getChunkTrackingView() instanceof UnionTrackingView, "the union did not hold");
                    FpvService.stop(observer);
                })
                .thenExecuteAfter(1, () -> {
                    check(FpvIslands.of(observer.getUUID()) == null, "the island outlived the view");
                    check(observer.getChunkTrackingView().equals(ChunkTrackingView.of(body,
                                    ((com.radaeli.create_rc.mixin.ChunkMapAccessor) level.getChunkSource().chunkMap)
                                            .createRc$playerViewDistance(observer))),
                            "the body's view was not restored: " + observer.getChunkTrackingView());
                    check(!observer.connection.chunkSender.isPending(camera.toLong()), "the island's chunk is still pending");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    private static long count(ChunkTrackingView.Positioned view) {
        long[] count = {0};
        view.forEach(pos -> count[0]++);
        return count[0];
    }

    /** The union of two circles holds each chunk once, either circle's, and equal unions are equal. */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "fpv_union_view")
    public static void theUnionViewHoldsEveryChunkOfBothCirclesOnce(GameTestHelper helper) {
        ChunkTrackingView.Positioned a = new ChunkTrackingView.Positioned(new ChunkPos(0, 0), 4);
        ChunkTrackingView.Positioned b = new ChunkTrackingView.Positioned(new ChunkPos(3, 0), 4);
        ChunkTrackingView.Positioned far = new ChunkTrackingView.Positioned(new ChunkPos(500, 500), 4);
        UnionTrackingView overlapping = new UnionTrackingView(a, b);
        java.util.Set<ChunkPos> seen = new java.util.HashSet<>();
        int[] total = {0};
        overlapping.forEach(pos -> {
            total[0]++;
            seen.add(pos);
        });
        check(total[0] == seen.size(), "a chunk was visited twice");
        java.util.Set<ChunkPos> expected = new java.util.HashSet<>();
        a.forEach(expected::add);
        b.forEach(expected::add);
        check(seen.equals(expected), "the union is not the two circles");
        check(overlapping.contains(0, 0) && overlapping.contains(7, 0) && !overlapping.contains(0, 50),
                "contains disagrees with the circles");
        check(new UnionTrackingView(a, far).contains(500, 500), "the far circle is not held");
        check(overlapping.equals(new UnionTrackingView(a, b)), "equal unions differ");
        check(!overlapping.equals(new UnionTrackingView(a, far)), "different unions are equal");
        check(UnionTrackingView.circlesOf(overlapping).size() == 2, "circles of a union");
        check(UnionTrackingView.circlesOf(ChunkTrackingView.EMPTY).isEmpty(), "circles of nothing");
        helper.succeed();
    }
}
