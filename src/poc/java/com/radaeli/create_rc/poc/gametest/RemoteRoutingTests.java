package com.radaeli.create_rc.poc.gametest;

import com.radaeli.create_rc.poc.CreateRcPocMod;
import com.radaeli.create_rc.poc.control.RemoteSignalRouter;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.radaeli.create_rc.poc.gametest.PocScene.FREQUENCY;
import static com.radaeli.create_rc.poc.gametest.PocScene.checkEquals;

/** POC 01: Remote Signal Routing with the original Linked Controller. */
@PrefixGameTestTemplate(false)
public final class RemoteRoutingTests {
    private static final BlockPos TARGET = new BlockPos(1200, 100, 1200);
    private static final BlockPos NEIGHBOUR = TARGET.offset(8, 0, 0);
    private static final BlockPos GROUND_RECEIVER = TARGET.offset(4, 0, 6);
    private static final BlockPos NATIVE_TRANSMITTER = TARGET.offset(4, 0, -6);
    private static final BlockPos PILOT = new BlockPos(0, 100, 0);
    private static final BlockPos LOCAL_RECEIVER = PILOT.offset(3, 0, 3);

    @GameTest(templateNamespace = CreateRcPocMod.MOD_ID, template = "empty", batch = "routing_overworld",
            timeoutTicks = 600)
    public static void remoteInputReachesOnlyTheTargetSublevel(GameTestHelper helper) {
        PocScene scene = new PocScene(helper);
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        RemoteSignalRouter router = RemoteSignalRouter.INSTANCE;

        scene.force(level, TARGET, 2);
        scene.force(level, PILOT, 1);
        for (BlockPos origin : List.of(TARGET, NEIGHBOUR)) {
            PocScene.platform(level, origin);
            PocScene.link(level, origin.above(), true);
        }
        for (BlockPos pos : List.of(GROUND_RECEIVER, LOCAL_RECEIVER)) {
            PocScene.place(level, pos.below(), Blocks.STONE.defaultBlockState());
            PocScene.link(level, pos, true);
        }
        PocScene.place(level, NATIVE_TRANSMITTER.below(), Blocks.STONE.defaultBlockState());
        PocScene.link(level, NATIVE_TRANSMITTER, false);

        List<PocScene.Vehicle> vehicles = new ArrayList<>();
        List<ServerPlayer> pilots = new ArrayList<>();
        // Pilots keeping their button down, with the phase of their 5-tick repeat. Create stores
        // manual entries in a set whose equality is their countdown: two pilots on the same
        // frequency pressing in the same tick collide and only one reaches the network.
        Map<ServerPlayer, Integer> holding = new HashMap<>();
        helper.onEachTick(() -> {
            vehicles.forEach(vehicle -> vehicle.drive(0, vehicle.origin().getY()));
            holding.forEach((pilot, phase) -> {
                if (helper.getTick() % 5 == phase) {
                    PocScene.button(pilot, true);
                }
            });
        });

        List<BlockPos> links = List.of(TARGET.above(), NEIGHBOUR.above(), GROUND_RECEIVER,
                LOCAL_RECEIVER, NATIVE_TRANSMITTER);

        helper.startSequence()
                .thenWaitUntil(() -> links.forEach(pos -> PocScene.awaitLink(level, pos)))
                .thenExecute(() -> links.forEach(pos -> PocScene.tune(level, pos, FREQUENCY[0], FREQUENCY[1])))
                .thenExecuteAfter(5, () -> {
                    vehicles.add(PocScene.assemble(level, TARGET));
                    vehicles.add(PocScene.assemble(level, NEIGHBOUR));
                })
                .thenExecuteAfter(20, () -> {
                    int range = AllConfigs.server().logistics.linkRange.get();
                    PocScene.check(Math.sqrt(PILOT.distSqr(TARGET)) > range * 2,
                            "pilot must be far outside the link range of " + range);
                    pilots.add(scene.pilot(PILOT));
                    pilots.add(scene.pilot(PILOT.offset(1, 0, 0)));
                    pilots.forEach(pilot -> PocScene.controller(pilot, FREQUENCY[0], FREQUENCY[1]));
                    // Control: without a session the original controller stays local.
                    holding.put(pilots.get(0), 0);
                    PocScene.button(pilots.get(0), true);
                })
                .thenExecuteAfter(10, () -> {
                    expect(level, vehicles, 0, 0, 0, 15, "without a session");
                    router.open(server, pilots.get(0).getUUID(),
                            new RemoteSignalRouter.Target(level.dimension(), vehicles.get(0).id()));
                })
                .thenExecuteAfter(10, () -> {
                    expect(level, vehicles, 15, 0, 0, 15, "one pilot pressing");
                    // A native transmitter next to both vehicles keeps its normal behaviour.
                    PocScene.place(level, NATIVE_TRANSMITTER.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                })
                .thenExecuteAfter(10, () -> {
                    expect(level, vehicles, 15, 15, 15, 15, "native transmitter on");
                    PocScene.place(level, NATIVE_TRANSMITTER.below(), Blocks.STONE.defaultBlockState());
                })
                .thenExecuteAfter(10, () -> {
                    expect(level, vehicles, 15, 0, 0, 15, "native transmitter off, remote untouched");
                    router.open(server, pilots.get(1).getUUID(),
                            new RemoteSignalRouter.Target(level.dimension(), vehicles.get(0).id()));
                    holding.put(pilots.get(1), 2);
                })
                .thenExecuteAfter(10, () -> {
                    holding.remove(pilots.get(0));
                    PocScene.button(pilots.get(0), false);
                })
                .thenExecuteAfter(10, () -> {
                    expect(level, vehicles, 15, 0, 0, 15, "second pilot keeps the shared frequency");
                    router.close(server, pilots.get(1).getUUID());
                    // Closing removes the remote part immediately; local input keeps working.
                    checkEquals(0, PocScene.received(level, vehicles.get(0).inPlot(TARGET.above())),
                            "target right after the session closed");
                    checkEquals(15, PocScene.received(level, LOCAL_RECEIVER), "local input after close");
                    router.open(server, pilots.get(1).getUUID(),
                            new RemoteSignalRouter.Target(level.dimension(), vehicles.get(0).id()));
                })
                .thenExecuteAfter(10, () -> {
                    expect(level, vehicles, 15, 0, 0, 15, "session reopened while held");
                    // Packet loss: no release is ever sent.
                    holding.clear();
                })
                .thenExecuteAfter(RemoteSignalRouter.TIMEOUT_TICKS + 5, () -> {
                    expect(level, vehicles, 0, 0, 0, 0, "after the input timed out");
                    pilots.forEach(pilot -> router.close(server, pilot.getUUID()));
                    checkEquals(0, router.sessionCount(), "sessions left");
                    PocScene.report("POC01", "overworld routing passed: target only, neighbour and ground "
                            + "receivers isolated, native signals intact, two pilots, close and timeout");
                    scene.unforceAll();
                })
                .thenSucceed();
    }

    private static void expect(ServerLevel level, List<PocScene.Vehicle> vehicles, int target, int neighbour,
                               int ground, int local, String when) {
        checkEquals(target, PocScene.received(level, vehicles.get(0).inPlot(TARGET.above())), "target, " + when);
        checkEquals(neighbour, PocScene.received(level, vehicles.get(1).inPlot(NEIGHBOUR.above())),
                "neighbour vehicle, " + when);
        checkEquals(ground, PocScene.received(level, GROUND_RECEIVER), "ground receiver, " + when);
        checkEquals(local, PocScene.received(level, LOCAL_RECEIVER), "pilot's local receiver, " + when);
    }

    @GameTest(templateNamespace = CreateRcPocMod.MOD_ID, template = "empty", batch = "routing_nether",
            timeoutTicks = 600)
    public static void remoteInputCrossesDimensions(GameTestHelper helper) {
        PocScene scene = new PocScene(helper);
        ServerLevel overworld = helper.getLevel();
        MinecraftServer server = overworld.getServer();
        ServerLevel nether = server.getLevel(Level.NETHER);
        BlockPos target = new BlockPos(1800, 180, 1800);
        BlockPos netherGround = target.offset(5, 0, 5);
        BlockPos pilotPos = new BlockPos(-400, 100, 0);
        BlockPos overworldReceiver = pilotPos.offset(3, 0, 3);

        scene.force(nether, target, 2);
        scene.force(overworld, pilotPos, 1);
        PocScene.platform(nether, target);
        PocScene.link(nether, target.above(), true);
        PocScene.place(nether, netherGround.below(), Blocks.STONE.defaultBlockState());
        PocScene.link(nether, netherGround, true);
        PocScene.place(overworld, overworldReceiver.below(), Blocks.STONE.defaultBlockState());
        PocScene.link(overworld, overworldReceiver, true);

        List<PocScene.Vehicle> vehicles = new ArrayList<>();
        List<ServerPlayer> holding = new ArrayList<>();
        helper.onEachTick(() -> {
            vehicles.forEach(vehicle -> vehicle.drive(0, vehicle.origin().getY()));
            if (helper.getTick() % 5 == 0) {
                holding.forEach(pilot -> PocScene.button(pilot, true));
            }
        });

        helper.startSequence()
                .thenWaitUntil(() -> {
                    PocScene.awaitLink(nether, target.above());
                    PocScene.awaitLink(nether, netherGround);
                    PocScene.awaitLink(overworld, overworldReceiver);
                })
                .thenExecute(() -> {
                    PocScene.tune(nether, target.above(), FREQUENCY[0], FREQUENCY[1]);
                    PocScene.tune(nether, netherGround, FREQUENCY[0], FREQUENCY[1]);
                    PocScene.tune(overworld, overworldReceiver, FREQUENCY[0], FREQUENCY[1]);
                })
                .thenExecuteAfter(5, () -> vehicles.add(PocScene.assemble(nether, target)))
                .thenExecuteAfter(20, () -> {
                    ServerPlayer pilot = scene.pilot(pilotPos);
                    PocScene.controller(pilot, FREQUENCY[0], FREQUENCY[1]);
                    RemoteSignalRouter.INSTANCE.open(server, pilot.getUUID(),
                            new RemoteSignalRouter.Target(Level.NETHER, vehicles.get(0).id()));
                    holding.add(pilot);
                })
                .thenExecuteAfter(15, () -> {
                    checkEquals(15, PocScene.received(nether, vehicles.get(0).inPlot(target.above())),
                            "nether target");
                    checkEquals(0, PocScene.received(nether, netherGround), "nether ground receiver");
                    checkEquals(15, PocScene.received(overworld, overworldReceiver), "pilot's local receiver");
                    PocScene.check(holding.get(0).level() == overworld, "pilot must not change dimension");
                    ServerPlayer pilot = holding.remove(0);
                    PocScene.button(pilot, false);
                })
                .thenExecuteAfter(5, () -> {
                    checkEquals(0, PocScene.received(nether, vehicles.get(0).inPlot(target.above())),
                            "nether target after release");
                    RemoteSignalRouter.INSTANCE.clear();
                    PocScene.report("POC01", "cross-dimension routing passed (overworld pilot, nether target)");
                    scene.unforceAll();
                })
                .thenSucceed();
    }
}
