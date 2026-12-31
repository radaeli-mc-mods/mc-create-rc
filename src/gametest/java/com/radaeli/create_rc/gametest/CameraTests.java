package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.fpv.camera.CameraRegistry;
import com.radaeli.create_rc.fpv.camera.CameraRegistry.CameraRef;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlock;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlockEntity;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.registry.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * FPV cameras: placement, identity, the server index, static links and the association with sublevels. Each test
 * has its own batch because {@link RcuScene} keeps shared state (see {@code RcuIdentityTests}), and its own area
 * of the test world, along z = 4000.
 */
@PrefixGameTestTemplate(false)
public final class CameraTests {
    private static final String TEMPLATE = "empty";

    private static BlockState cameraState(Direction facing) {
        return ModContent.FPV_CAMERA.get().defaultBlockState().setValue(FpvCameraBlock.FACING, facing);
    }

    private static void placeCamera(ServerLevel level, BlockPos pos, Direction facing) {
        level.setBlock(pos, cameraState(facing), 3);
    }

    @Nullable
    private static UUID cameraId(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof FpvCameraBlockEntity camera ? camera.cameraId() : null;
    }

    private static FpvCameraBlockEntity camera(ServerLevel level, BlockPos pos) {
        check(level.getBlockEntity(pos) instanceof FpvCameraBlockEntity, "no camera block entity at " + pos);
        return (FpvCameraBlockEntity) level.getBlockEntity(pos);
    }

    private static List<UUID> ids(List<CameraRef> refs) {
        return refs.stream().map(CameraRef::id).toList();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "camera_identity", timeoutTicks = 200)
    public static void aCameraFacesWhereThePlayerLooksGetsAnIdAndKeepsItAcrossSaving(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos pos = new BlockPos(3000, 100, 4000);
        RcuScene.force(level, pos, 1);
        ServerPlayer player = RcuScene.placer(level);
        UUID[] id = new UUID[1];

        helper.startSequence()
                .thenExecute(() -> {
                    ItemStack stack = new ItemStack(ModContent.FPV_CAMERA_ITEM.get());
                    BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                    // The view direction of a living entity is its head yaw, so both are set.
                    player.setXRot(0);
                    player.setYRot(-90);
                    player.setYHeadRot(-90);
                    BlockState east = ModContent.FPV_CAMERA.get()
                            .getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit));
                    check(east != null && east.getValue(FpvCameraBlock.FACING) == Direction.EAST,
                            "a player looking east must get an east-facing camera, got " + east);
                    player.setXRot(-90);
                    BlockState up = ModContent.FPV_CAMERA.get()
                            .getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit));
                    check(up != null && up.getValue(FpvCameraBlock.FACING) == Direction.UP,
                            "a player looking up must get an up-facing camera, got " + up);
                    placeCamera(level, pos, Direction.WEST);
                })
                .thenWaitUntil(() -> {
                    check(cameraId(level, pos) != null, "identity not assigned yet");
                    id[0] = cameraId(level, pos);
                })
                .thenExecute(() -> {
                    FpvCameraBlockEntity camera = camera(level, pos);
                    check(camera.fov() == FpvCameraBlockEntity.DEFAULT_FOV, "default field of view is not 70");
                    camera.setFov(200);
                    check(camera.fov() == FpvCameraBlockEntity.MAX_FOV, "field of view must be clamped to 110");
                    camera.setFov(5);
                    check(camera.fov() == FpvCameraBlockEntity.MIN_FOV, "field of view must be clamped to 30");
                    camera.setFov(90);

                    CompoundTag saved = camera.saveWithFullMetadata(level.registryAccess());
                    FpvCameraBlockEntity loaded = FpvCameraBlockEntity.loadStatic(pos, camera.getBlockState(), saved,
                            level.registryAccess()) instanceof FpvCameraBlockEntity reloaded ? reloaded : null;
                    check(loaded != null, "the saved block entity did not load back");
                    check(id[0].equals(loaded.cameraId()), "the camera id did not survive saving");
                    check(loaded.fov() == 90, "the field of view did not survive saving");
                    check(loaded.linkedRcu() == null, "a camera without a link gained one");

                    CameraRef ref = CameraRegistry.find(server, id[0]).orElse(null);
                    check(ref != null, "the camera is not in the registry");
                    check(ref.facing() == Direction.WEST, "the indexed facing is " + ref.facing());
                    check(ref.fov() == 90, "the indexed field of view is " + ref.fov());
                    check(ref.sublevel() == null, "a static camera reports a sublevel");
                    check(ref.pos().equals(pos), "the indexed position is " + ref.pos());
                    check(ref.dimension().equals(level.dimension()), "wrong dimension");
                })
                .thenExecute(() -> {
                    level.removeBlock(pos, false);
                    check(CameraRegistry.find(server, id[0]).isEmpty(), "a removed camera is still in the registry");
                    check(CameraRegistry.all(server).stream().noneMatch(ref -> ref.id().equals(id[0])),
                            "a removed camera is still listed");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    /** On the floor, from above: sneaking puts the base down, and turned forward the camera looks the way its player did. */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "camera_angle", timeoutTicks = 200)
    public static void sneakingFlipsACameraAndItsAngleTurnsTheView(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos pos = new BlockPos(3050, 100, 4000);
        RcuScene.force(level, pos, 1);
        ServerPlayer player = RcuScene.placer(level);

        helper.startSequence()
                .thenExecute(() -> {
                    ItemStack stack = new ItemStack(ModContent.FPV_CAMERA_ITEM.get());
                    BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
                    player.setXRot(80);
                    player.setYRot(-90);
                    player.setYHeadRot(-90);
                    BlockState down = ModContent.FPV_CAMERA.get()
                            .getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit));
                    check(down != null && down.getValue(FpvCameraBlock.FACING) == Direction.DOWN, "looking down gave " + down);
                    player.setShiftKeyDown(true);
                    BlockState standing = ModContent.FPV_CAMERA.get()
                            .getStateForPlacement(new BlockPlaceContext(player, InteractionHand.MAIN_HAND, stack, hit));
                    player.setShiftKeyDown(false);
                    check(standing != null && standing.getValue(FpvCameraBlock.FACING) == Direction.UP
                            && standing.getValue(FpvCameraBlock.HEADING) == Direction.EAST, "sneaking gave " + standing);
                    level.setBlock(pos, standing, 3);
                })
                .thenWaitUntil(() -> check(cameraId(level, pos) != null, "identity not assigned yet"))
                .thenExecute(() -> {
                    FpvCameraBlockEntity camera = camera(level, pos);
                    check(camera.angle() == 0, "a new camera is turned by " + camera.angle());
                    camera.setAngle(500);
                    check(camera.angle() == 90, "the angle must be clamped to 90, not " + camera.angle());
                    CompoundTag saved = camera.saveWithFullMetadata(level.registryAccess());
                    check(FpvCameraBlockEntity.loadStatic(pos, camera.getBlockState(), saved, level.registryAccess())
                            instanceof FpvCameraBlockEntity loaded && loaded.angle() == 90 && loaded.fov() == camera.fov(),
                            "the angle did not survive saving");
                    CameraRef ref = CameraRegistry.find(server, camera.cameraId()).orElseThrow();
                    Vector3d look = ref.view().transform(new Vector3d(0, 0, -1));
                    Vector3d up = ref.view().transform(new Vector3d(0, 1, 0));
                    check(look.distance(1, 0, 0) < 1e-6 && up.distance(0, 1, 0) < 1e-6,
                            "turned forward it must look east and upright, not " + look + " with " + up + " up");
                    check(camera.getBlockState().rotate(level, pos, Rotation.CLOCKWISE_90).getValue(FpvCameraBlock.HEADING)
                            == Direction.SOUTH, "a turned vehicle must turn the camera's heading");
                })
                .thenExecute(() -> level.removeBlock(pos, false))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "camera_static_selection", timeoutTicks = 300)
    public static void aStaticRcuGetsOnlyItsLinkedCamerasInRangeSortedById(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos rcuPos = new BlockPos(3100, 100, 4000);
        List<BlockPos> linked = List.of(rcuPos.east(4), rcuPos.east(8), rcuPos.north(6), rcuPos.south(10));
        BlockPos unlinked = rcuPos.west(5);
        BlockPos far = rcuPos.east(40);
        BlockPos farUnforced = rcuPos.east(31);
        RcuScene.force(level, rcuPos, 2);
        RcuScene.force(level, far, 1);
        ServerPlayer owner = RcuScene.placer(level);
        UUID[] rcu = new UUID[1];
        List<UUID> expected = new ArrayList<>();
        UUID[] farId = new UUID[1];
        UUID[] unlinkedId = new UUID[1];

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.placeUnit(level, rcuPos, owner);
                    linked.forEach(pos -> placeCamera(level, pos, Direction.NORTH));
                    placeCamera(level, unlinked, Direction.NORTH);
                    placeCamera(level, far, Direction.NORTH);
                    placeCamera(level, farUnforced, Direction.EAST);
                })
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, rcuPos) != null && RcuScene.entry(level, RcuScene.unitId(level, rcuPos)) != null,
                            "the RCU is not indexed yet");
                    rcu[0] = RcuScene.unitId(level, rcuPos);
                    for (BlockPos pos : linked) {
                        check(cameraId(level, pos) != null, "camera identity not assigned at " + pos);
                    }
                    check(cameraId(level, unlinked) != null && cameraId(level, far) != null
                            && cameraId(level, farUnforced) != null, "camera identity not assigned");
                })
                .thenExecute(() -> {
                    RcuEntry entry = RcuScene.entry(level, rcu[0]);
                    check(entry.sublevelId() == null, "the RCU must be static");
                    check(CameraRegistry.camerasOf(server, entry).isEmpty(), "unlinked cameras were returned");

                    for (BlockPos pos : linked) {
                        camera(level, pos).setLinkedRcu(rcu[0]);
                        expected.add(cameraId(level, pos));
                    }
                    farId[0] = cameraId(level, far);
                    unlinkedId[0] = cameraId(level, unlinked);
                    camera(level, far).setLinkedRcu(rcu[0]);
                    camera(level, farUnforced).setLinkedRcu(rcu[0]);
                    expected.add(cameraId(level, farUnforced));
                    expected.sort(Comparator.naturalOrder());

                    List<UUID> got = ids(CameraRegistry.camerasOf(server, entry));
                    check(got.equals(expected), "expected " + expected + " but got " + got);
                    check(!got.contains(farId[0]), "a camera 40 blocks away was returned");
                    check(!got.contains(unlinkedId[0]), "an unlinked camera was returned");
                    check(CameraRegistry.camerasOf(server, entry).stream().allMatch(ref -> ref.linkedRcu().equals(rcu[0])),
                            "a returned camera does not carry the link");
                })
                .thenExecute(() -> {
                    RcuEntry entry = RcuScene.entry(level, rcu[0]);
                    UUID first = expected.get(0);
                    BlockPos firstPos = CameraRegistry.find(server, first).orElseThrow().pos();
                    camera(level, firstPos).setLinkedRcu(null);
                    check(!ids(CameraRegistry.camerasOf(server, entry)).contains(first), "an unlinked camera is still returned");

                    UUID second = expected.get(1);
                    BlockPos secondPos = CameraRegistry.find(server, second).orElseThrow().pos();
                    level.removeBlock(secondPos, false);
                    check(!ids(CameraRegistry.camerasOf(server, entry)).contains(second), "a removed camera is still returned");
                    check(CameraRegistry.find(server, second).isEmpty(), "a removed camera is still found");
                    check(ids(CameraRegistry.camerasOf(server, entry)).size() == expected.size() - 2,
                            "the remaining cameras changed");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "camera_copy", timeoutTicks = 200)
    public static void aCopiedCameraGetsANewIdAndTheOriginalKeepsItsOwn(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos original = new BlockPos(3200, 100, 4000);
        BlockPos copy = original.east(3);
        RcuScene.force(level, original, 1);
        UUID[] id = new UUID[1];

        helper.startSequence()
                .thenExecute(() -> placeCamera(level, original, Direction.NORTH))
                .thenWaitUntil(() -> {
                    check(cameraId(level, original) != null, "identity not assigned yet");
                    id[0] = cameraId(level, original);
                })
                .thenExecute(() -> {
                    // A pick-block copy or a schematic carries the id of the source block.
                    placeCamera(level, copy, Direction.NORTH);
                    camera(level, copy).setCameraId(id[0]);
                })
                .thenWaitUntil(() -> {
                    check(cameraId(level, copy) != null && !id[0].equals(cameraId(level, copy)),
                            "the copy kept the id of the original");
                })
                .thenExecute(() -> {
                    check(id[0].equals(cameraId(level, original)), "the original lost its id");
                    check(CameraRegistry.find(server, id[0]).orElseThrow().pos().equals(original),
                            "the original is no longer the registered one");
                    check(CameraRegistry.find(server, cameraId(level, copy)).orElseThrow().pos().equals(copy),
                            "the copy is not registered under its new id");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "camera_link", timeoutTicks = 300)
    public static void shiftClickLinksAndEmptyHandUnlinksSubjectToTheRules(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos rcuPos = new BlockPos(3300, 100, 4000);
        BlockPos near = rcuPos.east(5);
        BlockPos far = rcuPos.east(40);
        BlockPos farRcuPos = new BlockPos(3300, 100, 4100);
        RcuScene.force(level, rcuPos, 1);
        RcuScene.force(level, far, 1);
        RcuScene.force(level, farRcuPos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer stranger = RcuScene.placer(level);
        UUID[] rcu = new UUID[2];

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.placeUnit(level, rcuPos, owner);
                    RcuScene.placeUnit(level, farRcuPos, owner);
                    placeCamera(level, near, Direction.NORTH);
                    placeCamera(level, far, Direction.NORTH);
                })
                .thenWaitUntil(() -> {
                    rcu[0] = RcuScene.unitId(level, rcuPos);
                    rcu[1] = RcuScene.unitId(level, farRcuPos);
                    check(rcu[0] != null && rcu[1] != null && cameraId(level, near) != null, "identities not assigned yet");
                })
                .thenExecute(() -> {
                    RcuScene.stand(owner, near);
                    RcuScene.hold(owner, RcuScene.controller(null));
                    RcuScene.rightClick(owner, near, true);
                    check(camera(level, near).linkedRcu() == null, "an unpaired controller linked a camera");

                    RcuScene.hold(owner, RcuScene.controller(rcu[0]));
                    RcuScene.rightClick(owner, near, false);
                    check(camera(level, near).linkedRcu() == null, "a click without Shift linked a camera");

                    var claimed = RcuScene.rightClick(owner, near, true);
                    check(rcu[0].equals(camera(level, near).linkedRcu()), "Shift + right-click did not link the camera");
                    check(claimed.getUseBlock() == net.neoforged.neoforge.common.util.TriState.FALSE,
                            "the link click must be claimed");

                    // Too far: the camera is 40 blocks from the RCU.
                    RcuScene.hold(owner, RcuScene.controller(rcu[0]));
                    RcuScene.rightClick(owner, far, true);
                    check(camera(level, far).linkedRcu() == null, "a camera beyond 32 blocks was linked");
                    // The second RCU is far from the near camera too.
                    RcuScene.hold(owner, RcuScene.controller(rcu[1]));
                    RcuScene.rightClick(owner, near, true);
                    check(rcu[0].equals(camera(level, near).linkedRcu()), "a refused link replaced the existing one");
                })
                .thenExecute(() -> {
                    RcuScene.hold(stranger, RcuScene.controller(rcu[0]));
                    RcuScene.stand(stranger, far);
                    RcuScene.rightClick(stranger, far, true);
                    // Public by default: the far camera is still refused for distance, not access.
                    check(camera(level, far).linkedRcu() == null, "a camera beyond 32 blocks was linked");

                    var unit = RcuScene.unit(level, rcuPos);
                    com.radaeli.create_rc.rcu.RcuRegistry.applyAccess(server, unit,
                            com.radaeli.create_rc.rcu.AccessMode.PRIVATE, java.util.Set.of());
                    placeCamera(level, rcuPos.west(3), Direction.NORTH);
                })
                .thenWaitUntil(() -> check(cameraId(level, rcuPos.west(3)) != null, "identity not assigned yet"))
                .thenExecute(() -> {
                    BlockPos target = rcuPos.west(3);
                    RcuScene.hold(stranger, RcuScene.controller(rcu[0]));
                    RcuScene.rightClick(stranger, target, true);
                    check(camera(level, target).linkedRcu() == null, "a stranger linked a camera to a private RCU");
                    RcuScene.hold(owner, RcuScene.controller(rcu[0]));
                    RcuScene.rightClick(owner, target, true);
                    check(rcu[0].equals(camera(level, target).linkedRcu()), "the owner could not link their own RCU");
                })
                .thenExecute(() -> {
                    RcuScene.hold(owner, ItemStack.EMPTY);
                    RcuScene.rightClick(owner, near, false);
                    check(rcu[0].equals(camera(level, near).linkedRcu()), "an empty hand without Shift cleared the link");
                    RcuScene.rightClick(owner, near, true);
                    check(camera(level, near).linkedRcu() == null, "Shift + empty hand did not clear the link");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "camera_sublevel", timeoutTicks = 400)
    public static void aSublevelRcuGetsTheCamerasOnItsSublevelAndTheirIdsSurviveTheMove(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3400, 100, 4000);
        BlockPos rcuPos = origin.above();
        BlockPos cameraPos = origin.offset(1, 1, 0);
        BlockPos outside = origin.offset(8, 1, 0);
        RcuScene.force(level, origin, 1);
        ServerPlayer owner = RcuScene.placer(level);
        UUID[] ids = new UUID[3];
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.placeUnit(level, rcuPos, owner);
                    level.setBlock(origin.offset(1, 0, 0), Blocks.STONE.defaultBlockState(), 3);
                    placeCamera(level, cameraPos, Direction.SOUTH);
                    placeCamera(level, outside, Direction.SOUTH);
                })
                .thenWaitUntil(() -> {
                    ids[0] = RcuScene.unitId(level, rcuPos);
                    ids[1] = cameraId(level, cameraPos);
                    ids[2] = cameraId(level, outside);
                    check(ids[0] != null && ids[1] != null && ids[2] != null, "identities not assigned yet");
                })
                .thenExecuteAfter(5, () -> {
                    RcuEntry entry = RcuScene.entry(level, ids[0]);
                    check(entry != null && entry.sublevelId() == null, "the RCU must start static");
                    camera(level, cameraPos).setLinkedRcu(ids[0]);
                    check(ids(CameraRegistry.camerasOf(server, entry)).equals(List.of(ids[1])),
                            "the linked static camera must belong to the static RCU");
                    vehicle[0] = RcuScene.assembleWith(level, origin, List.of(cameraPos));
                })
                .thenWaitUntil(() -> {
                    RcuEntry entry = RcuScene.entry(level, ids[0]);
                    check(entry != null && vehicle[0].sublevelId().equals(entry.sublevelId()), "the RCU is not on the sublevel yet");
                    CameraRef ref = CameraRegistry.find(server, ids[1]).orElse(null);
                    check(ref != null && vehicle[0].sublevelId().equals(ref.sublevel()),
                            "the camera is not registered on the sublevel yet");
                })
                .thenExecute(() -> {
                    RcuEntry entry = RcuScene.entry(level, ids[0]);
                    CameraRef ref = CameraRegistry.find(server, ids[1]).orElseThrow();
                    check(ref.pos().equals(vehicle[0].inPlot(cameraPos)), "the camera position is not the plot position: " + ref.pos());
                    check(ref.facing() == Direction.SOUTH, "the facing changed in the move");
                    List<CameraRef> cameras = CameraRegistry.camerasOf(server, entry);
                    check(ids(cameras).equals(List.of(ids[1])), "the sublevel RCU got " + ids(cameras));
                    check(CameraRegistry.find(server, ids[2]).isPresent()
                            && CameraRegistry.find(server, ids[2]).get().sublevel() == null,
                            "the camera left on the ground changed");
                    check(ids[1].equals(cameraId(level, vehicle[0].inPlot(cameraPos))),
                            "the camera id did not survive the move");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }
}
