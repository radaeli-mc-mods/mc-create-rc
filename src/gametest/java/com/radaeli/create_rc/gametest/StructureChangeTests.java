package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.camera.CameraRegistry;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlock;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlockEntity;
import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.loading.LoadingService;
import com.radaeli.create_rc.pairing.PairingRules;
import com.radaeli.create_rc.pairing.PairingService;
import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuIndex;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RcuSavedData;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.LifecycleScene.expectClosed;
import static com.radaeli.create_rc.gametest.PilotScene.expectSignal;
import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * Phase 9: what happens to identity, sessions, loading and signals when the structure changes: split, merge,
 * assembly, disassembly and destruction (PRD 7). Each test has its own batch, because {@link RcuScene} and
 * {@link LoadingService} keep shared state.
 */
@PrefixGameTestTemplate(false)
public final class StructureChangeTests {
    private static final String TEMPLATE = "empty";

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_split", timeoutTicks = 800)
    public static void aSplitFollowsTheRcuAndLeavesTheSeparatedCameraBehind(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        LoadingConfig.override("gracePeriodTicks", 20);
        BlockPos origin = new BlockPos(5000, 100, 8000);
        // A small end with the RCU and a camera, one block of bridge, and a larger end with another camera.
        BlockPos bridge = origin.offset(2, 0, 0);
        BlockPos nearCamera = origin.offset(0, 1, 1);
        BlockPos farCamera = origin.offset(5, 1, 0);
        List<BlockPos> blocks = new ArrayList<>();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                blocks.add(origin.offset(x, 0, z));
            }
        }
        blocks.add(bridge);
        for (int x = 3; x <= 8; x++) {
            for (int z = -3; z <= 3; z++) {
                blocks.add(origin.offset(x, 0, z));
            }
        }
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.NEARBY));
        UUID[] rcu = new UUID[1];
        UUID[] cameras = new UUID[2];
        UUID[] before = new UUID[1];
        Session[] sessions = new Session[2];
        BlockPos[] plotBridge = new BlockPos[1];
        helper.onEachTick(() -> LifecycleScene.heartbeats(server, pilot));

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.force(level, origin, 2);
                    blocks.forEach(pos -> level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3));
                    RcuScene.placeUnit(level, origin.above(), pilot);
                    for (BlockPos pos : List.of(nearCamera, farCamera)) {
                        level.setBlock(pos, ModContent.FPV_CAMERA.get().defaultBlockState()
                                .setValue(FpvCameraBlock.FACING, Direction.NORTH), 3);
                    }
                })
                .thenWaitUntil(() -> {
                    rcu[0] = RcuScene.unitId(level, origin.above());
                    check(rcu[0] != null, "RCU identity not assigned yet");
                    cameras[0] = cameraId(level, nearCamera);
                    cameras[1] = cameraId(level, farCamera);
                    check(cameras[0] != null && cameras[1] != null, "camera identities not assigned yet");
                })
                .thenExecuteAfter(2, () -> {
                    List<BlockPos> all = new ArrayList<>(blocks);
                    all.add(nearCamera);
                    all.add(farCamera);
                    all.add(origin.above());
                    ServerSubLevel vehicle = LifecycleScene.assemble(level, origin, all);
                    before[0] = vehicle.getUniqueId();
                    plotBridge[0] = bridge.offset(vehicle.getPlot().getCenterBlock().subtract(origin));
                })
                .thenWaitUntil(() -> {
                    LifecycleScene.awaitInstalled(server, rcu[0]);
                    check(camerasOf(server, rcu[0]).size() == 2, "waiting for both cameras on the vehicle");
                })
                .thenExecute(() -> {
                    RcuScene.hold(pilot, PilotScene.controller(rcu[0]));
                    check(PilotActivity.start(server, pilot) == SessionService.Outcome.OPENED, "no pilot");
                    sessions[0] = PilotScene.sessionOf(pilot);
                    sessions[1] = LifecycleScene.view(server, pilot, rcu[0]);
                    // Watch the camera that the split is going to take away.
                    if (!cameras[1].equals(FpvService.selectedCamera(sessions[1].id()).orElse(null))) {
                        FpvService.cycle(server, pilot, 1);
                    }
                    check(cameras[1].equals(FpvService.selectedCamera(sessions[1].id()).orElse(null)),
                            "the far camera is not selected");
                    check(LoadingService.references().holderCount(before[0]) == 2, "two sessions, two holders");
                })
                .thenExecuteAfter(5, () -> level.setBlock(plotBridge[0], Blocks.AIR.defaultBlockState(), 3))
                .thenWaitUntil(() -> {
                    List<CameraRegistry.CameraRef> own = camerasOf(server, rcu[0]);
                    check(own.size() == 1, "waiting for the split; the RCU still has " + own.size() + " cameras");
                })
                .thenExecuteAfter(40, () -> {
                    RcuEntry entry = LifecycleScene.entry(server, rcu[0]);
                    SubLevel holding = Sable.HELPER.getContaining(level, RcuRegistry.blockPosOf(entry));
                    check(holding != null && holding.getUniqueId().equals(entry.sublevelId()),
                            "the index does not point at the sublevel that holds the block");
                    check(rcu[0].equals(RcuScene.unitId(level, RcuRegistry.blockPosOf(entry))),
                            "the block carries another identity after the split");
                    check(cameras[0].equals(camerasOf(server, rcu[0]).get(0).id()),
                            "the camera that stayed with the RCU is not the one listed");
                    check(sessions[0].state() == SessionState.ACTIVE, "the pilot is " + sessions[0].state());
                    check(sessions[1].state() == SessionState.ACTIVE, "the view is " + sessions[1].state());
                    check(cameras[0].equals(FpvService.selectedCamera(sessions[1].id()).orElse(null)),
                            "the view did not move to the camera still on the installation");
                    for (Session session : sessions) {
                        check(entry.sublevelId().equals(
                                        LoadingService.references().sublevelOf(session.id()).orElse(null)),
                                "a reference did not follow the RCU");
                    }
                    check(LoadingService.references().holderCount(entry.sublevelId()) == 2, "holders were duplicated");
                    check(LoadingService.loader().requestCount() == 1,
                            "sublevels requested after the grace period: " + LoadingService.loader().requestCount());
                    check(LoadingService.loader().forceTicketCount() == 1,
                            "force tickets: " + LoadingService.loader().forceTicketCount());
                    check(RemoteSignalRouter.INSTANCE.isBound(sessions[0].id()), "the pilot lost its route");
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_merge", timeoutTicks = 800)
    public static void aMergeLeavesOneRcuAndBringsEveryoneToIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        LoadingConfig.override("gracePeriodTicks", 20);
        // Only one of the two has a GPS: the merge leaves the survivor with its own upgrades and adds nothing.
        PilotScene.Rig a = PilotScene.Rig.at(level, new BlockPos(5100, 100, 8000)).withGps();
        PilotScene.Rig b = PilotScene.Rig.at(level, new BlockPos(5112, 100, 8000));
        ServerPlayer first = PilotScene.pilot(level, a.origin().offset(0, 0, PilotScene.STANDOFF));
        ServerPlayer second = PilotScene.pilot(level, b.origin().offset(0, 0, PilotScene.STANDOFF));
        RcuScene.Vehicle[] vehicles = new RcuScene.Vehicle[2];
        Session[] sessions = new Session[4];
        UUID[] survivor = new UUID[1];
        UUID[] retired = new UUID[1];
        // Where the first rig's floor centre lands in the plot of the second: beside it, so the two are one piece.
        BlockPos[] landing = new BlockPos[1];
        PilotScene.Holding holding = new PilotScene.Holding();
        helper.onEachTick(() -> {
            LifecycleScene.heartbeats(server, first, second);
            holding.tick(helper.getTick());
        });

        helper.startSequence()
                .thenExecute(() -> {
                    a.place(first);
                    b.place(second);
                })
                .thenWaitUntil(() -> {
                    a.awaitReady();
                    b.awaitReady();
                })
                .thenExecute(() -> {
                    a.tune();
                    b.tune();
                })
                .thenExecuteAfter(5, () -> {
                    vehicles[0] = a.assemble();
                    vehicles[1] = b.assemble();
                })
                .thenWaitUntil(() -> {
                    LifecycleScene.awaitInstalled(server, a.rcuId());
                    LifecycleScene.awaitInstalled(server, b.rcuId());
                })
                .thenExecute(() -> {
                    sessions[0] = PilotScene.startPilot(server, first, a.rcuId());
                    sessions[1] = PilotScene.startPilot(server, second, b.rcuId());
                    sessions[2] = LifecycleScene.view(server, first, a.rcuId());
                    sessions[3] = LifecycleScene.view(server, second, b.rcuId());
                    check(LoadingService.loader().requestCount() == 2, "two vehicles, two requests");
                })
                .thenExecuteAfter(10, () -> {
                    landing[0] = vehicles[1].inPlot(b.origin()).offset(3, 0, 0);
                    LifecycleScene.move(level,
                            LifecycleScene.rigBlocks(a).stream().map(vehicles[0]::inPlot).toList(),
                            vehicles[0].inPlot(a.origin()), landing[0]);
                })
                .thenWaitUntil(() -> {
                    RcuIndex index = RcuRegistry.indexOf(server);
                    check(index.isRetired(a.rcuId()) || index.isRetired(b.rcuId()), "waiting for the merge");
                })
                .thenExecute(() -> {
                    RcuIndex index = RcuRegistry.indexOf(server);
                    retired[0] = index.isRetired(a.rcuId()) ? a.rcuId() : b.rcuId();
                    survivor[0] = retired[0].equals(a.rcuId()) ? b.rcuId() : a.rcuId();
                    check(!index.isRetired(survivor[0]), "both RCUs were retired");
                    check(index.find(survivor[0]).orElseThrow().gps() == survivor[0].equals(a.rcuId()),
                            "the merge changed the survivor's GPS");
                    check(index.find(retired[0]).isEmpty(), "the retired RCU is still an installation");
                    check(survivor[0].equals(RcuRegistry.resolve(server, retired[0])), "the alias is not resolved");
                    check(vehicles[1].sublevelId().equals(LifecycleScene.entry(server, survivor[0]).sublevelId()),
                            "the survivor is not on the merged sublevel");
                    holding.start(first, 0);
                    holding.start(second, 2);
                })
                .thenExecuteAfter(40, () -> {
                    for (Session session : sessions) {
                        check(session.state() == SessionState.ACTIVE, "a session is " + session.state() + " "
                                + session.closeReason().orElse(null));
                        check(survivor[0].equals(session.intent().rcuId()), "a session stayed on the retired RCU");
                        check(vehicles[1].sublevelId().equals(
                                        LoadingService.references().sublevelOf(session.id()).orElse(null)),
                                "a reference is not on the merged sublevel");
                    }
                    check(LoadingService.references().holderCount(vehicles[1].sublevelId()) == 4, "holders");
                    check(LoadingService.loader().requestCount() == 1,
                            "requests after the merge: " + LoadingService.loader().requestCount());
                    check(LoadingService.loader().forceTicketCount() == 1, "force tickets were duplicated");
                    check(RemoteSignalRouter.INSTANCE.boundCount() == 2,
                            "bound pilots: " + RemoteSignalRouter.INSTANCE.boundCount());
                    BlockPos moved = landing[0].offset(1, 1, 0);
                    expectSignal("the receiver that came with the merge", 15, PilotScene.received(level, moved));
                    expectSignal("the receiver already there", 15,
                            PilotScene.receivedAt(vehicles[1], level, b.inside()));
                    expectOutput(level, vehicles, landing[0], a, b, survivor[0], retired[0]);

                    // An item still bound to the retired identity reaches the survivor, with no new pairing.
                    ServerPlayer late = retired[0].equals(a.rcuId()) ? first : second;
                    holding.release(first);
                    holding.release(second);
                    PilotActivity.stop(late);
                    check(PilotActivity.start(server, late) == SessionService.Outcome.OPENED,
                            "the old binding was refused");
                    check(survivor[0].equals(PilotScene.sessionOf(late).intent().rcuId()),
                            "the old binding opened the retired RCU");
                    check(PilotScene.sessionOf(late).state() == SessionState.ACTIVE, "the new pilot is not active");
                    check(RcuScene.heldBinding(late).equals(retired[0]), "the item was rewritten");

                    // Nothing new can be paired to the retired block.
                    BlockPos retiredBlock = retired[0].equals(a.rcuId()) ? landing[0].above()
                            : vehicles[1].inPlot(b.rcuPos());
                    ServerPlayer stranger = RcuScene.placer(level);
                    stranger.setItemInHand(InteractionHand.MAIN_HAND, RcuScene.controller(null));
                    check(PairingService.pair(stranger, level, retiredBlock, InteractionHand.MAIN_HAND)
                            == PairingRules.Outcome.UNKNOWN_RCU, "a retired RCU accepted a pairing");

                    // The draw is saved: reloading the data does not repeat it.
                    RcuSavedData data = server.overworld().getDataStorage()
                            .computeIfAbsent(RcuSavedData.FACTORY, RcuSavedData.DATA_NAME);
                    CompoundTag saved = data.save(new CompoundTag(), level.registryAccess());
                    RcuIndex reloaded = RcuSavedData.FACTORY.deserializer()
                            .apply(saved, level.registryAccess()).index();
                    check(survivor[0].equals(reloaded.resolve(retired[0])), "the alias was not saved");
                    check(reloaded.find(retired[0]).isEmpty(), "the retired entry came back");
                    check(reloaded.find(survivor[0]).isPresent(), "the survivor was not saved");
                })
                // Disassembling moves the retired block once more: it must not become an installation again.
                .thenExecuteAfter(2, () -> {
                    List<BlockPos> everything = new ArrayList<>(
                            LifecycleScene.rigBlocks(b).stream().map(vehicles[1]::inPlot).toList());
                    BlockPos plotOffset = landing[0].subtract(a.origin());
                    LifecycleScene.rigBlocks(a).forEach(pos -> everything.add(pos.offset(plotOffset)));
                    LifecycleScene.move(level, everything, vehicles[1].inPlot(b.origin()), b.origin().above(10));
                })
                .thenExecuteAfter(30, () -> {
                    RcuIndex index = RcuRegistry.indexOf(server);
                    check(index.find(retired[0]).isEmpty(), "the retired block was registered again");
                    check(index.isRetired(retired[0]), "the alias was lost");
                    check(LifecycleScene.entry(server, survivor[0]).sublevelId() == null, "the survivor is not static");
                    check(LifecycleScene.entry(server, survivor[0]).gps() == survivor[0].equals(a.rcuId()),
                            "the disassembly lost or added a GPS");
                    check(SessionRegistry.pilot().size() == 0, "a pilot survived the disassembly");
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_two_units",
            timeoutTicks = 300)
    public static void twoRcusOfOneVehicleAreNotMerged(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        PilotScene.Rig rig = PilotScene.Rig.at(level, new BlockPos(5200, 100, 8000));
        ServerPlayer owner = PilotScene.pilot(level, rig.origin().offset(0, 0, 20));
        BlockPos other = rig.origin().offset(-1, 1, -1);
        UUID[] second = new UUID[1];
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];

        helper.startSequence()
                .thenExecute(() -> {
                    rig.place(owner);
                    RcuScene.placeUnit(level, other, owner);
                })
                .thenWaitUntil(() -> {
                    rig.awaitReady();
                    second[0] = RcuScene.unitId(level, other);
                    check(second[0] != null, "identity not assigned yet");
                })
                .thenExecuteAfter(2, () -> {
                    List<BlockPos> blocks = new ArrayList<>(LifecycleScene.rigBlocks(rig));
                    blocks.add(other);
                    ServerSubLevel subLevel = LifecycleScene.assemble(level, rig.origin(), blocks);
                    BlockPos plot = rig.rcuPos().offset(subLevel.getPlot().getCenterBlock().subtract(rig.origin()));
                    vehicle[0] = new RcuScene.Vehicle(subLevel.getUniqueId(), rig.rcuPos(), plot);
                })
                .thenExecuteAfter(30, () -> {
                    check(!RcuRegistry.isRetired(server, rig.rcuId()) && !RcuRegistry.isRetired(server, second[0]),
                            "an assembly was taken for a merge");
                    check(vehicle[0].sublevelId().equals(LifecycleScene.entry(server, rig.rcuId()).sublevelId()),
                            "the first RCU is not on the vehicle");
                    check(vehicle[0].sublevelId().equals(LifecycleScene.entry(server, second[0]).sublevelId()),
                            "the second RCU is not on the vehicle");
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_disassembly",
            timeoutTicks = 600)
    public static void aDisassemblyEndsThePilotKeepsTheIdentityAndReleasesTheLoading(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        LoadingConfig.override("fpvLocalView", false); // this test is about the stream
        LoadingConfig.override("gracePeriodTicks", 20);
        PilotScene.Rig rig = PilotScene.Rig.at(level, new BlockPos(5300, 100, 8000));
        ServerPlayer pilot = PilotScene.pilot(level, rig.origin().offset(0, 0, PilotScene.STANDOFF));
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];
        Session[] sessions = new Session[2];
        PilotScene.Holding holding = new PilotScene.Holding();
        helper.onEachTick(() -> {
            LifecycleScene.heartbeats(server, pilot);
            holding.tick(helper.getTick());
        });

        PilotScene.build(helper.startSequence(), rig, pilot, built -> vehicle[0] = built)
                .thenWaitUntil(() -> LifecycleScene.awaitInstalled(server, rig.rcuId()))
                .thenExecute(() -> {
                    sessions[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    sessions[1] = LifecycleScene.view(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenExecuteAfter(10, () -> {
                    expectSignal("input before disassembly", 15,
                            PilotScene.receivedAt(vehicle[0], level, rig.inside()));
                    LifecycleScene.disassemble(level, rig, vehicle[0]);
                })
                .thenExecuteAfter(3, () -> {
                    check(LifecycleScene.entry(server, rig.rcuId()).sublevelId() == null, "the RCU is not static");
                    check(rig.rcuId().equals(RcuScene.unitId(level, rig.rcuPos())), "the identity changed");
                    expectClosed("the pilot", sessions[0], CloseReason.DISASSEMBLED);
                    check(RemoteSignalRouter.INSTANCE.boundCount() == 0, "a route outlived the pilot");
                    check(!level.getBlockState(rig.rcuPos()).getValue(RemoteControlUnitBlock.POWERED),
                            "the RCU still outputs a pilot");
                    check(LoadingService.references().holderTotal() == 0, "a reference outlived the sublevel");
                    expectSignal("input after disassembly", 0, PilotScene.received(level, rig.inside()));
                })
                // The sublevel's cameras were never linked to a static RCU, so the view ends after its window.
                .thenWaitUntil(() -> check(sessions[1].state() == SessionState.CLOSED,
                        "waiting for the view to give up: " + sessions[1].state()))
                .thenExecuteAfter(25, () -> {
                    check(LoadingService.loader().requestCount() == 0, "a request outlived the disassembly");
                    check(LoadingService.loader().chunkTicketCount() == 0, "region tickets left");
                    check(LoadingService.loader().forceTicketCount() == 0, "force tickets left");
                    check(RemoteViewTracker.INSTANCE.viewerCount() == 0, "a viewer is left");
                    check(RemoteViewTracker.INSTANCE.viewTicketCount() == 0, "a view ticket is left");
                    holding.clear();
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_assembly_view",
            timeoutTicks = 600)
    public static void aStaticViewThatIsAssembledAndDisassembledKeepsItsCamera(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        LoadingConfig.override("fpvLocalView", false); // this test is about the stream
        LoadingConfig.override("gracePeriodTicks", 20);
        PilotScene.Rig rig = PilotScene.Rig.at(level, new BlockPos(5400, 100, 8000));
        BlockPos cameraPos = rig.origin().offset(0, 1, 1);
        ServerPlayer observer = PilotScene.pilot(level, rig.origin().offset(0, 0, PilotScene.STANDOFF));
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];
        Session[] session = new Session[1];
        UUID[] camera = new UUID[1];
        helper.onEachTick(() -> LifecycleScene.heartbeats(server, observer));

        helper.startSequence()
                .thenExecute(() -> rig.place(observer))
                .thenWaitUntil(() -> {
                    rig.awaitReady();
                    camera[0] = cameraId(level, cameraPos);
                    check(camera[0] != null, "camera identity not assigned yet");
                })
                .thenExecute(() -> {
                    rig.tune();
                    ((FpvCameraBlockEntity) level.getBlockEntity(cameraPos)).setLinkedRcu(rig.rcuId());
                })
                .thenExecuteAfter(2, () -> {
                    session[0] = LifecycleScene.view(server, observer, rig.rcuId());
                    check(session[0].state() == SessionState.ACTIVE, "the static view is not active");
                    check(LoadingService.references().holderTotal() == 0, "a static view took a reference");
                })
                .thenExecuteAfter(5, () -> vehicle[0] = rig.assemble())
                .thenExecuteAfter(5, () -> {
                    check(session[0].state() == SessionState.ACTIVE, "assembly interrupted the view: "
                            + session[0].state());
                    check(camera[0].equals(FpvService.selectedCamera(session[0].id()).orElse(null)),
                            "the view lost its camera");
                    check(vehicle[0].sublevelId().equals(
                                    LoadingService.references().sublevelOf(session[0].id()).orElse(null)),
                            "the assembled installation is not held loaded");
                    check(RemoteViewTracker.INSTANCE.viewTicketCount() == 1, "the camera on a sublevel loads nothing");
                    LifecycleScene.disassemble(level, rig, vehicle[0]);
                })
                .thenExecuteAfter(5, () -> {
                    check(session[0].state() == SessionState.ACTIVE, "disassembly ended the static view: "
                            + session[0].state() + " " + session[0].closeReason().orElse(null));
                    check(camera[0].equals(FpvService.selectedCamera(session[0].id()).orElse(null)),
                            "the view lost its linked camera");
                    check(LoadingService.references().holderTotal() == 0, "a static view holds a reference");
                    check(RemoteViewTracker.INSTANCE.viewTicketCount() == 0, "a static camera loads chunks");
                })
                .thenExecuteAfter(30, () -> {
                    check(LoadingService.loader().requestCount() == 0, "a request outlived the disassembly");
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_destroyed",
            timeoutTicks = 600)
    public static void aDestroyedSublevelTakesItsRcuAndEverySessionWithIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        LoadingConfig.override("gracePeriodTicks", 20);
        PilotScene.Rig rig = PilotScene.Rig.at(level, new BlockPos(5500, 100, 8000));
        ServerPlayer first = PilotScene.pilot(level, rig.origin().offset(0, 0, PilotScene.STANDOFF));
        ServerPlayer second = PilotScene.pilot(level, rig.origin().offset(1, 0, PilotScene.STANDOFF));
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];
        Session[] sessions = new Session[3];
        helper.onEachTick(() -> LifecycleScene.heartbeats(server, first, second));

        PilotScene.build(helper.startSequence(), rig, first, built -> vehicle[0] = built)
                .thenWaitUntil(() -> LifecycleScene.awaitInstalled(server, rig.rcuId()))
                .thenExecute(() -> {
                    sessions[0] = PilotScene.startPilot(server, first, rig.rcuId());
                    sessions[1] = PilotScene.startPilot(server, second, rig.rcuId());
                    sessions[2] = LifecycleScene.view(server, first, rig.rcuId());
                })
                .thenExecuteAfter(10, () -> {
                    RcuScene.releaseHolds();
                    SubLevelContainer.getContainer(level).removeSubLevel(
                            RcuScene.loaded(level, vehicle[0]), SubLevelRemovalReason.REMOVED);
                })
                .thenExecuteAfter(3, () -> {
                    check(RcuRegistry.indexOf(server).find(rig.rcuId()).isEmpty(), "the RCU is still indexed");
                    for (Session session : sessions) {
                        expectClosed("a session", session, CloseReason.RCU_DESTROYED);
                    }
                    check(RemoteSignalRouter.INSTANCE.boundCount() == 0, "a route is left");
                    check(RemoteViewTracker.INSTANCE.viewerCount() == 0, "a viewer is left");
                    check(LoadingService.references().holderTotal() == 0, "a reference is left");
                })
                .thenExecuteAfter(25, () -> {
                    check(LoadingService.loader().requestCount() == 0, "a request is left");
                    check(LoadingService.loader().chunkTicketCount() == 0, "region tickets left");
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    private static List<CameraRegistry.CameraRef> camerasOf(MinecraftServer server, UUID rcu) {
        return CameraRegistry.camerasOf(server, LifecycleScene.entry(server, rcu));
    }

    private static UUID cameraId(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof FpvCameraBlockEntity camera ? camera.cameraId() : null;
    }

    /** After a merge only the survivor's block shows a pilot. */
    private static void expectOutput(ServerLevel level, RcuScene.Vehicle[] vehicles, BlockPos landing,
                                     PilotScene.Rig a, PilotScene.Rig b, UUID survivor, UUID retired) {
        for (BlockPos pos : List.of(landing.above(), vehicles[1].inPlot(b.rcuPos()))) {
            UUID id = RcuScene.unitId(level, pos);
            check(survivor.equals(id) || retired.equals(id), "no merged RCU at " + pos);
            boolean powered = level.getBlockState(pos).getValue(RemoteControlUnitBlock.POWERED);
            check(powered == survivor.equals(id), (survivor.equals(id) ? "the survivor" : "the retired RCU")
                    + " output is " + powered);
        }
    }
}
