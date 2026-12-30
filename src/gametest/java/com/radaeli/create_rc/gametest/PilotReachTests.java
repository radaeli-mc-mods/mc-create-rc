package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.loading.LoadingService;
import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionState;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.radaeli.create_rc.gametest.PilotScene.expectSignal;
import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * The range of a controller: extended only while its pilot observes the installation through FPV, and never
 * leaving an input behind when a link stops reaching.
 */
@PrefixGameTestTemplate(false)
public final class PilotReachTests {
    private static final String TEMPLATE = "empty";

    private PilotReachTests() {
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "reach_fpv",
            timeoutTicks = 600)
    public static void theRangeIsExtendedOnlyWhileTheViewIsActive(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(3700, 100, 3000);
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
                .thenWaitUntil(() -> check(session[0].state() == SessionState.ACTIVE, "the pilot is not active yet"))
                .thenExecuteAfter(10, () -> {
                    check(!RemoteSignalRouter.INSTANCE.isBound(session[0].id()), "a pilot without FPV is routed");
                    expectSignal("without FPV", 0, PilotScene.receivedAt(installed[0], level, rig.inside()));
                })
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                .thenWaitUntil(() -> expectSignal("with FPV", 15, PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    // Leaving the view while the button is still held: the input must go in the same tick.
                    FpvService.stop(pilot);
                    check(!RemoteSignalRouter.INSTANCE.isBound(session[0].id()), "the pilot is still routed");
                    expectSignal("right after leaving FPV", 0, PilotScene.receivedAt(installed[0], level, rig.inside()));
                    check(session[0].state() == SessionState.ACTIVE, "leaving FPV ended the pilot");
                })
                .thenExecuteAfter(10, () -> expectSignal("still held, without FPV", 0,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                .thenWaitUntil(() -> expectSignal("back in FPV", 15, PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> holding.release(pilot))
                .thenExecuteAfter(5, () -> expectSignal("after release", 0,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    /**
     * The reported bug: a controller held near an installation powers it through Create's own range; the
     * installation leaves that range while the button is held; the release must still reach it.
     */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "reach_release",
            timeoutTicks = 600)
    public static void aReleaseReachesAReceiverThatLeftTheNativeRange(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        BlockPos origin = new BlockPos(3740, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 20));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding();
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecuteAfter(5, () -> {
                    // No session at all: this is Create's own controller and range.
                    RcuScene.hold(pilot, PilotScene.controller(null));
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> expectSignal("held nearby", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    BlockPos far = origin.offset(0, 0, PilotScene.STANDOFF);
                    pilot.setPos(far.getX() + 0.5, far.getY(), far.getZ() + 0.5);
                })
                // The held button keeps repeating from far away.
                .thenExecuteAfter(15, () -> holding.release(pilot))
                .thenExecuteAfter(5, () -> {
                    expectSignal("released out of range", 0, PilotScene.receivedAt(installed[0], level, rig.inside()));
                    expectSignal("ground receiver", 0, PilotScene.received(level, rig.outside()));
                })
                .thenExecute(() -> {
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    /**
     * The reported bug: a vehicle flown far from everything that keeps chunks loaded must stay controllable while
     * its pilot observes it. The fixture's own holds are dropped first, so only the mod's loading keeps it alive.
     */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "reach_far_flight",
            timeoutTicks = 2400)
    public static void aVehicleFlownFarAwayStaysUnderControl(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        // A lane of its own: the flight along X must not meet the blocks another test left in the world.
        BlockPos origin = new BlockPos(3800, 100, 4600);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding().withHeartbeats(server);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        Session[] session = new Session[1];
        double[] startX = new double[1];
        boolean[] flying = new boolean[1];
        helper.onEachTick(() -> {
            holding.tick(helper.getTick());
            // The client keeps both sessions alive whether a button is held or not.
            if (helper.getTick() % 10 == 3) {
                PilotActivity.heartbeat(server, pilot);
                FpvService.heartbeat(server, pilot);
            }
            if (installed[0] != null) {
                RcuScene.drive(level, installed[0], flying[0] ? FAR_FLIGHT_SPEED : 0, origin.getY() + 0.5);
            }
        });

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> session[0] = PilotScene.startPilot(server, pilot, rig.rcuId()))
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                .thenExecute(() -> holding.start(pilot, 0))
                .thenWaitUntil(() -> expectSignal("before the flight", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> holding.release(pilot))
                .thenWaitUntil(() -> expectSignal("released before the flight", 0,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    RcuScene.releaseHolds();
                    startX[0] = RcuScene.loaded(level, installed[0]).logicalPose().position().x();
                    flying[0] = true;
                })
                .thenWaitUntil(() -> {
                    var subLevel = RcuScene.loaded(level, installed[0]);
                    check(subLevel != null, "the vehicle was unloaded during the flight: " + describe(session[0]));
                    double flown = subLevel.logicalPose().position().x() - startX[0];
                    check(flown > FAR_FLIGHT_DISTANCE, "flying, " + (int) flown + " blocks so far");
                })
                .thenExecute(() -> {
                    flying[0] = false;
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> expectSignal("far away (" + describe(session[0]) + ")", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> holding.release(pilot))
                .thenWaitUntil(() -> expectSignal("released far away", 0,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    /** Blocks per second: faster than terrain around a fresh position becomes ticking at rest. */
    private static final double FAR_FLIGHT_SPEED = 40;
    /** Far beyond the fixture's forced chunks and twice the native link range. */
    private static final double FAR_FLIGHT_DISTANCE = 1200;

    private static String describe(Session session) {
        String fpv = SessionRegistry.fpv().sessions().stream()
                .map(view -> view.state() + "/" + view.closeReason().orElse(null)).toList().toString();
        return "pilot " + session.state() + "/" + session.closeReason().orElse(null) + ", fpv " + fpv + ", routed " + RemoteSignalRouter.INSTANCE.isBound(session.id())
                + ", loader " + LoadingService.loader().requestCount() + " requests";
    }
}
