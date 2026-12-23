package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.FpvSignal;
import com.radaeli.create_rc.fpv.camera.CameraRegistry;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlock;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlockEntity;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * Phase 7 on the server: switching cameras with the camera keys (PRD 9.5), the HUD status (PRD 12.2, 12.3), and
 * the camera's own field of view set through Create's value box (PRD 9.4). The HUD itself, the signal screen,
 * the player's field of view override and sound run on the client and are checked in game.
 */
@PrefixGameTestTemplate(false)
public final class FpvCameraSwitchTests {
    private static final String TEMPLATE = "empty";

    private static void placeCamera(ServerLevel level, BlockPos pos, Direction facing) {
        level.setBlock(pos, ModContent.FPV_CAMERA.get().defaultBlockState().setValue(FpvCameraBlock.FACING, facing), 3);
    }

    private static boolean isObserving(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getValue(FpvCameraBlock.OBSERVING);
    }

    @Nullable
    private static FpvCameraBlockEntity camera(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof FpvCameraBlockEntity camera ? camera : null;
    }

    @Nullable
    private static UUID cameraId(ServerLevel level, BlockPos pos) {
        FpvCameraBlockEntity camera = camera(level, pos);
        return camera == null ? null : camera.cameraId();
    }

    @Nullable
    private static Session sessionOf(ServerPlayer player) {
        return SessionRegistry.fpv().sessions().stream()
                .filter(session -> session.intent().playerId().equals(player.getUUID()))
                .findFirst()
                .orElse(null);
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "fpv_camera_keys", timeoutTicks = 400)
    public static void theCameraKeysWalkTheStableOrderAndTheStatusFollowsTheSession(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3120, 100, 5000);
        BlockPos[] cameras = {origin.offset(3, 0, 0), origin.offset(-3, 0, 0), origin.offset(0, 0, 3)};
        RcuScene.force(level, origin, 1);
        ServerPlayer observer = RcuScene.placer(level);
        observer.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 600.5);
        UUID[] rcu = new UUID[1];
        Session[] session = new Session[1];
        helper.onEachTick(() -> FpvService.heartbeat(server, observer));

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.placeUnit(level, origin, observer);
                    for (BlockPos pos : cameras) {
                        placeCamera(level, pos, Direction.NORTH);
                    }
                    // One of them is the preview block, which must be shown and lit like the others.
                    level.setBlock(cameras[2], ModContent.NEW_FPV_CAMERA.get().defaultBlockState(), 3);
                })
                .thenWaitUntil(() -> {
                    rcu[0] = RcuScene.unitId(level, origin);
                    check(rcu[0] != null, "RCU identity not assigned yet");
                    for (BlockPos pos : cameras) {
                        check(cameraId(level, pos) != null, "camera identity not assigned yet at " + pos);
                    }
                })
                .thenExecute(() -> {
                    for (BlockPos pos : cameras) {
                        camera(level, pos).setLinkedRcu(rcu[0]);
                    }
                    check(FpvService.start(server, observer, rcu[0], null, true) == SessionService.Outcome.OPENED,
                            "the view did not open");
                    session[0] = sessionOf(observer);
                    check(session[0] != null && session[0].state() == SessionState.ACTIVE, "the view is not active");

                    FpvPayloads.Status status = FpvService.status(server, session[0]);
                    check(status.session().equals(session[0].id()), "the status names another session");
                    check(FpvSignal.byId(status.signal()) == FpvSignal.CONNECTED, "an active view is not CONNECTED");
                    check(status.speed() < 0, "a static installation has no speed, got " + status.speed());
                    check(!status.piloting(), "an observer without a pilot session is reported as piloting");

                    List<CameraRegistry.CameraRef> order = CameraRegistry.camerasOf(server, RcuScene.entry(level, rcu[0]));
                    check(order.size() == 3, "the RCU must own three cameras, got " + order.size());
                    UUID id = session[0].id();
                    check(order.get(0).id().equals(FpvService.selectedCamera(id).orElse(null)), "the first camera is not shown");
                    check(isObserving(level, order.get(0).pos()), "first camera OBSERVING must be true");
                    check(!isObserving(level, order.get(1).pos()), "second camera OBSERVING must be false");
                    FpvService.activity(observer, FpvPayloads.Activity.Action.CAMERA_NEXT);
                    check(order.get(1).id().equals(FpvService.selectedCamera(id).orElse(null)), "next did not go to the second");
                    check(!isObserving(level, order.get(0).pos()), "previous camera OBSERVING must turn off on switch");
                    check(isObserving(level, order.get(1).pos()), "new camera OBSERVING must turn on on switch");
                    FpvService.activity(observer, FpvPayloads.Activity.Action.CAMERA_NEXT);
                    FpvService.activity(observer, FpvPayloads.Activity.Action.CAMERA_NEXT);
                    check(order.get(0).id().equals(FpvService.selectedCamera(id).orElse(null)), "next did not wrap around");
                    FpvService.activity(observer, FpvPayloads.Activity.Action.CAMERA_PREVIOUS);
                    check(order.get(2).id().equals(FpvService.selectedCamera(id).orElse(null)),
                            "previous did not wrap to the last");
                    check(session[0].state() == SessionState.ACTIVE, "switching cameras disturbed the session");
                    FpvService.stop(observer);
                    check(!isObserving(level, order.get(2).pos()), "camera OBSERVING must turn off when FPV stops");
                    check(FpvService.start(server, observer, rcu[0], null, true) == SessionService.Outcome.OPENED,
                            "the view did not reopen");
                    session[0] = sessionOf(observer);
                })
                .thenExecute(() -> {
                    for (BlockPos pos : cameras) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    }
                })
                .thenExecuteAfter(2, () -> {
                    check(FpvSignal.byId(FpvService.status(server, session[0]).signal()) == FpvSignal.CAMERA_UNAVAILABLE,
                            "with no camera left the status must be CAMERA_UNAVAILABLE");
                    FpvService.activity(observer, FpvPayloads.Activity.Action.CAMERA_NEXT);
                    check(session[0].state() == SessionState.INTERRUPTED, "a camera key changed an interrupted session");
                    FpvService.stop(observer);
                    check(FpvSignal.byId(FpvService.status(server, session[0]).signal()) == FpvSignal.ENDED,
                            "a voluntary stop must end the HUD session quietly");
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "fpv_camera_fov_box", timeoutTicks = 200)
    public static void theFieldOfViewBoxSetsTheCameraDefaultInSteps(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos pos = new BlockPos(3160, 100, 5000);
        RcuScene.force(level, pos, 1);

        helper.startSequence()
                .thenExecute(() -> placeCamera(level, pos, Direction.EAST))
                .thenWaitUntil(() -> check(cameraId(level, pos) != null, "identity not assigned yet"))
                .thenExecute(() -> {
                    FpvCameraBlockEntity camera = camera(level, pos);
                    ScrollValueBehaviour box = camera.getBehaviour(ScrollValueBehaviour.TYPE);
                    check(box != null, "the camera has no field of view box");
                    check(box.getValue() == 70, "the box does not start at the default, got " + box.getValue());
                    box.setValue(87);
                    check(camera.fov() == 85, "87 must snap to the 85 step, got " + camera.fov());
                    check(box.getValue() == 85, "the box must show the stepped value, got " + box.getValue());
                    box.setValue(500);
                    check(camera.fov() == FpvCameraBlockEntity.MAX_FOV, "the box must stop at 110, got " + camera.fov());
                    box.setValue(40);
                    check(CameraRegistry.find(server, camera.cameraId()).map(ref -> ref.fov() == 40).orElse(false),
                            "the registry does not see the new default");
                    camera.setFov(95);
                    check(box.getValue() == 95, "setting the field of view directly did not update the box");
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                })
                .thenSucceed();
    }
}
