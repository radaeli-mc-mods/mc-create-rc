package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionState;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.PilotScene.expectSignal;
import static com.radaeli.create_rc.gametest.PilotScene.receivedAt;
import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * How a pilot session ends and what it leaves behind: stopping, timeouts, the controller or the RCU going
 * away, death, and logging out. Each test has its own batch because {@link RcuScene} keeps shared state.
 */
@PrefixGameTestTemplate(false)
public final class PilotLifecycleTests {
    private static final String TEMPLATE = "empty";

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_stop", timeoutTicks = 300)
    public static void stoppingRemovesTheRemoteInputInTheSameTick(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3710, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding().withHeartbeats(server);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        Session[] session = new Session[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    session[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                // Activation waits until the installation is ready, which may take a sweep after assembly.
                .thenWaitUntil(() -> expectSignal("remote input while piloting", 15,
                        receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    PilotActivity.stop(pilot);
                    expectClosedWith(session[0], CloseReason.VOLUNTARY);
                    check(!RemoteSignalRouter.INSTANCE.isBound(session[0].id()), "the stopped pilot is still routed");
                    expectSignal("input in the tick of the stop", 0, receivedAt(installed[0], level, rig.inside()));
                })
                .thenExecuteAfter(10, () -> expectSignal("input while the button is still down after the stop", 0,
                        receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_timeout", timeoutTicks = 400)
    public static void aPilotWithoutHeartbeatsEndsAndLosesItsInput(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3720, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding();
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        Session[] session = new Session[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    session[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> awaitClosed(session[0]))
                .thenExecute(() -> {
                    expectClosedWith(session[0], CloseReason.TIMEOUT);
                    expectSignal("input after the timeout", 0, receivedAt(installed[0], level, rig.inside()));
                    holding.clear();
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_heartbeat",
            timeoutTicks = 400)
    public static void heartbeatsKeepAPilotAlive(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3730, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding();
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        Session[] session = new Session[1];
        boolean[] beating = new boolean[1];
        // Longer than the activity timeout, so a pilot without heartbeats would be closed well before the end.
        helper.onEachTick(() -> {
            holding.tick(helper.getTick());
            if (beating[0] && helper.getTick() % 10 == 0) {
                PilotActivity.heartbeat(server, pilot);
                FpvService.heartbeat(server, pilot);
            }
        });

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    session[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                .thenExecuteAfter(10, () -> beating[0] = true)
                .thenExecuteAfter(120, () -> {
                    check(session[0].state() == SessionState.ACTIVE,
                            "a heartbeating pilot was closed: " + session[0].closeReason());
                    expectSignal("input while heartbeating", 15, receivedAt(installed[0], level, rig.inside()));
                    beating[0] = false;
                    PilotActivity.stop(pilot);
                })
                .thenExecute(() -> {
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_equipment",
            timeoutTicks = 300)
    public static void removingTheControllerEndsThePilotAsEquipmentRemoved(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3740, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding();
        Session[] session = new Session[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> { })
                .thenExecute(() -> {
                    session[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.release(pilot);
                })
                .thenExecuteAfter(5, () -> RcuScene.hold(pilot, ItemStack.EMPTY))
                .thenWaitUntil(() -> awaitClosed(session[0]))
                .thenExecute(() -> {
                    expectClosedWith(session[0], CloseReason.EQUIPMENT_REMOVED);
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_item_changed",
            timeoutTicks = 300)
    public static void replacingTheControllerEndsThePilotAsItemChanged(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3750, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding();
        Session[] session = new Session[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> { })
                .thenExecute(() -> {
                    session[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.release(pilot);
                })
                .thenExecuteAfter(5, () -> RcuScene.hold(pilot, PilotScene.controller(UUID.randomUUID())))
                .thenWaitUntil(() -> awaitClosed(session[0]))
                .thenExecute(() -> {
                    expectClosedWith(session[0], CloseReason.ITEM_CHANGED);
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_rcu_broken",
            timeoutTicks = 300)
    public static void breakingTheRcuEndsItsPilot(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3760, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding();
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        Session[] session = new Session[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    session[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenExecuteAfter(5, () -> level.setBlock(installed[0].inPlot(rig.rcuPos()),
                        Blocks.AIR.defaultBlockState(), 3))
                .thenWaitUntil(() -> awaitClosed(session[0]))
                .thenExecute(() -> {
                    expectClosedWith(session[0], CloseReason.RCU_DESTROYED);
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_death", timeoutTicks = 300)
    public static void dyingEndsThePilot(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3770, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding();
        Session[] session = new Session[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> { })
                .thenExecute(() -> {
                    session[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenExecuteAfter(5, () -> {
                    holding.clear();
                    SessionRegistry.onLivingDeath(new LivingDeathEvent(pilot, pilot.damageSources().generic()));
                    expectClosedWith(session[0], CloseReason.DEATH);
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_logout", timeoutTicks = 300)
    public static void loggingOutEndsThePilot(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3780, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding();
        Session[] session = new Session[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> { })
                .thenExecute(() -> {
                    session[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenExecuteAfter(5, () -> {
                    holding.clear();
                    SessionRegistry.onPlayerLoggedOut(new PlayerEvent.PlayerLoggedOutEvent(pilot));
                    expectClosedWith(session[0], CloseReason.LOGOUT);
                    check(SessionRegistry.all().isEmpty(), "a session survived the logout");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "pilot_access", timeoutTicks = 300)
    public static void revokingAccessEndsThePilotAsAccessRevoked(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3790, 100, 3000);
        // The owner is someone else: the pilot can only use the RCU through the shared list.
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding().withHeartbeats(server);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        Session[] session = new Session[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, owner, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    RcuRegistry.applyAccess(server, RcuScene.unit(level, installed[0].inPlot(rig.rcuPos())),
                            AccessMode.SHARED, Set.of(pilot.getUUID()));
                    session[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                .thenWaitUntil(() -> expectSignal("input before the revocation", 15,
                        receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> RcuRegistry.applyAccess(server,
                        RcuScene.unit(level, installed[0].inPlot(rig.rcuPos())), AccessMode.SHARED, Set.of()))
                // The tick check finds the pilot refused and closes its session, with no action from the test.
                .thenWaitUntil(() -> awaitClosed(session[0]))
                .thenExecute(() -> {
                    expectClosedWith(session[0], CloseReason.ACCESS_REVOKED);
                    expectSignal("input after the revocation", 0, receivedAt(installed[0], level, rig.inside()));
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    private static boolean awaitClosed(Session session) {
        check(session.closeReason().isPresent(), "the pilot is still " + session.state());
        return true;
    }

    private static void expectClosedWith(Session session, CloseReason reason) {
        check(session.closeReason().orElse(null) == reason,
                "the pilot closed for " + session.closeReason().orElse(null) + " instead of " + reason);
    }
}
