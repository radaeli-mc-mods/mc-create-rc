package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;

import static com.radaeli.create_rc.gametest.PilotScene.expectSignal;
import static com.radaeli.create_rc.gametest.RcuScene.check;

/** Where a pilot's remote input goes: into the installation its controller is bound to, and nowhere else. */
@PrefixGameTestTemplate(false)
public final class PilotRoutingTests {
    private static final String TEMPLATE = "empty";

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_routing",
            timeoutTicks = 600)
    public static void aControllerReachesOnlyItsOwnInstallation(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        // Beyond twice the link range from the target, so Create's own range cannot reach it (checked below).
        BlockPos pilotPos = new BlockPos(3500, 100, 3000 + PilotScene.STANDOFF);
        BlockPos local = pilotPos.offset(3, 0, 3);
        ServerPlayer pilot = PilotScene.pilot(level, pilotPos);
        PilotScene.Rig target = PilotScene.Rig.at(level, new BlockPos(3500, 100, 3000));
        PilotScene.Rig neighbour = PilotScene.Rig.at(level, new BlockPos(3500, 100, 3020));
        PilotScene.Holding holding = new PilotScene.Holding().withHeartbeats(server);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[2];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.force(level, pilotPos, 1);
                    target.place(pilot);
                    neighbour.place(pilot);
                    PilotScene.linkOnFloor(level, local, true);
                })
                .thenWaitUntil(() -> {
                    target.awaitReady();
                    neighbour.awaitReady();
                    PilotScene.awaitLink(level, local);
                })
                .thenExecute(() -> {
                    target.tune();
                    neighbour.tune();
                    PilotScene.tune(level, local);
                })
                .thenExecuteAfter(5, () -> {
                    installed[0] = target.assemble();
                    installed[1] = neighbour.assemble();
                })
                .thenExecuteAfter(5, () -> {
                    int range = AllConfigs.server().logistics.linkRange.get();
                    check(Math.sqrt(pilotPos.distSqr(target.origin())) > range * 2,
                            "the pilot must be outside the native link range of the target");
                    RcuScene.hold(pilot, PilotScene.controller(target.rcuId()));
                    holding.start(pilot, 0);
                })
                .thenExecuteAfter(10, () -> {
                    // Without a session the controller works as Create's own: only the local receiver is lit.
                    expectSignal("local, without a session", 15, PilotScene.received(level, local));
                    expectSignal("target, without a session", 0,
                            PilotScene.receivedAt(installed[0], level, target.inside()));
                    expectSignal("neighbour, without a session", 0,
                            PilotScene.receivedAt(installed[1], level, neighbour.inside()));
                    check(PilotActivity.start(server, pilot) == SessionService.Outcome.OPENED,
                            "the pilot did not start");
                })
                // Activation waits until the installation is ready, which may take a tick after assembly.
                .thenWaitUntil(() -> check(PilotScene.sessionOf(pilot).state() == SessionState.ACTIVE,
                        "the pilot is not active yet"))
                .thenExecuteAfter(5, () -> expectSignal("target, piloting without FPV", 0,
                        PilotScene.receivedAt(installed[0], level, target.inside())))
                // The FPV view is what extends the range.
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, target.rcuId()))
                .thenWaitUntil(() -> expectSignal("target installation", 15,
                        PilotScene.receivedAt(installed[0], level, target.inside())))
                .thenExecute(() -> {
                    expectSignal("neighbour installation", 0,
                            PilotScene.receivedAt(installed[1], level, neighbour.inside()));
                    expectSignal("ground receiver outside the installation", 0,
                            PilotScene.received(level, target.outside()));
                    expectSignal("local, with a session", 15, PilotScene.received(level, local));
                    holding.release(pilot);
                })
                .thenExecuteAfter(5, () -> {
                    expectSignal("target after release", 0, PilotScene.receivedAt(installed[0], level, target.inside()));
                    expectSignal("local after release", 0, PilotScene.received(level, local));
                })
                .thenExecute(() -> {
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    /** Verifies the plan's "queda de uma sessão": one pilot ending leaves the other pilot's input in place. */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_routing_two",
            timeoutTicks = 500)
    public static void aPilotEndingLeavesTheOtherPilotsInputInPlace(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3520, 100, 3000);
        ServerPlayer first = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        ServerPlayer second = PilotScene.pilot(level, origin.offset(1, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding().withHeartbeats(server);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, first, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> RcuRegistry.applyAccess(server,
                        RcuScene.unit(level, installed[0].inPlot(rig.rcuPos())), AccessMode.PUBLIC, Set.of()))
                .thenExecute(() -> {
                    PilotScene.startPilot(server, first, rig.rcuId());
                    PilotScene.startPilot(server, second, rig.rcuId());
                    holding.start(first, 0);
                    holding.start(second, 2);
                })
                .thenWaitUntil(() -> {
                    PilotScene.awaitView(server, first, rig.rcuId());
                    PilotScene.awaitView(server, second, rig.rcuId());
                })
                // Activation waits until the installation is ready, which may take a tick after assembly.
                .thenWaitUntil(() -> expectSignal("both pilots pressing", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    PilotActivity.stop(first);
                    holding.release(first);
                })
                .thenExecuteAfter(10, () -> expectSignal("the second pilot keeps its input", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> holding.release(second))
                .thenExecuteAfter(5, () -> expectSignal("both released", 0,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_routing_nether",
            timeoutTicks = 600)
    public static void aControllerReachesAnInstallationInAnotherDimension(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel overworld = helper.getLevel();
        MinecraftServer server = overworld.getServer();
        ServerLevel nether = server.getLevel(Level.NETHER);
        BlockPos pilotPos = new BlockPos(3600, 100, 3100);
        BlockPos local = pilotPos.offset(3, 0, 3);
        ServerPlayer pilot = PilotScene.pilot(overworld, pilotPos);
        PilotScene.Rig target = PilotScene.Rig.at(nether, new BlockPos(3600, 180, 3000));
        PilotScene.Holding holding = new PilotScene.Holding().withHeartbeats(server);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        helper.startSequence()
                .thenExecute(() -> {
                    RcuScene.force(overworld, pilotPos, 1);
                    target.place(pilot);
                    PilotScene.linkOnFloor(overworld, local, true);
                })
                .thenWaitUntil(() -> {
                    target.awaitReady();
                    PilotScene.awaitLink(overworld, local);
                })
                .thenExecute(() -> {
                    target.tune();
                    PilotScene.tune(overworld, local);
                })
                .thenExecuteAfter(5, () -> {
                    installed[0] = target.assemble();
                    RcuScene.hold(pilot, PilotScene.controller(target.rcuId()));
                    holding.start(pilot, 0);
                })
                .thenExecuteAfter(10, () -> check(PilotActivity.start(server, pilot) == SessionService.Outcome.OPENED,
                        "the pilot did not start across dimensions"))
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, target.rcuId()))
                // Activation waits until the installation is ready, which may take a sweep after assembly.
                .thenWaitUntil(() -> expectSignal("nether installation", 15,
                        PilotScene.receivedAt(installed[0], nether, target.inside())))
                .thenExecute(() -> {
                    expectSignal("nether ground receiver", 0, PilotScene.received(nether, target.outside()));
                    expectSignal("overworld local receiver", 15, PilotScene.received(overworld, local));
                    check(pilot.level() == overworld, "the pilot must not change dimension");
                    holding.release(pilot);
                })
                .thenExecuteAfter(5, () -> expectSignal("nether installation after release", 0,
                        PilotScene.receivedAt(installed[0], nether, target.inside())))
                .thenExecute(() -> {
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }
}
