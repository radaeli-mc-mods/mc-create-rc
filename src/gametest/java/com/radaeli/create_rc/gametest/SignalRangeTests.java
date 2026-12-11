package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.FpvSignal;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.loading.LoadingService;
import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.range.RangeSettings;
import com.radaeli.create_rc.session.InterruptCause;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionManager;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3d;
import org.slf4j.LoggerFactory;

import java.util.Optional;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * What a link out of range keeps and what it lets go of (adjustment phase A1): the view waits with no time limit and
 * the installation is not kept loaded for it, nor for a pilot who cannot reach it. Ranges are small enough to test:
 * the copper antenna reaches 700 blocks, Create 256.
 */
@PrefixGameTestTemplate(false)
public final class SignalRangeTests {
    private static final String TEMPLATE = "empty";
    private static final RangeSettings TEST_RANGES = new RangeSettings(700, 1000, 1500, false, 2000, 0.30, true);
    private static final int GRACE = 20;

    private SignalRangeTests() {
    }

    private static void moveTo(ServerPlayer player, BlockPos origin, int distance) {
        player.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5 + distance);
    }

    private static Optional<Session> sessionOf(SessionManager manager, ServerPlayer player) {
        return manager.sessions().stream()
                .filter(session -> session.intent().playerId().equals(player.getUUID()))
                .findFirst();
    }

    private static Session requireFpv(ServerPlayer player) {
        Session session = sessionOf(SessionRegistry.fpv(), player).orElse(null);
        check(session != null, "the player has no FPV session");
        return session;
    }

    private static void expectWaitingForRange(String what, Session session) {
        check(session.state() == SessionState.INTERRUPTED
                        && session.interruptCause().orElse(null) == InterruptCause.OUT_OF_RANGE,
                what + ": the session is " + session.state() + " " + session.interruptCause().orElse(null)
                        + " " + session.closeReason().orElse(null));
    }

    private static void expectNothingLoaded(String what) {
        check(LoadingService.references().holderTotal() == 0,
                what + ": holders " + LoadingService.references().holderTotal());
        check(LoadingService.loader().requestCount() == 0,
                what + ": requests " + LoadingService.loader().requestCount());
        check(LoadingService.loader().chunkTicketCount() == 0 && LoadingService.loader().forceTicketCount() == 0,
                what + ": tickets are left");
    }

    private static void reset(MinecraftServer server) {
        RcuScene.releaseAll();
        LoadingService.onServerStopping(server);
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "signal_fpv_unloaded",
            timeoutTicks = 3000)
    public static void aViewOutOfRangeOpensOnStaticLoadsNothingAndComesBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        BlockPos origin = new BlockPos(7600, 100, 3000);
        ServerPlayer observer = PilotScene.pilot(level, origin.offset(0, 0, 900));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin).withAntenna(1);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        helper.onEachTick(() -> {
            if (helper.getTick() % 10 == 3) {
                FpvService.heartbeat(server, observer);
            }
        });

        LoadingTests.unload(PilotScene.build(helper.startSequence(), rig, observer,
                        vehicle -> installed[0] = vehicle), level, server, rig, installed)
                .thenExecute(() -> {
                    // Set here: unloading the rig clears the overrides.
                    LoadingConfig.override("rangeSettings", TEST_RANGES);
                    LoadingConfig.override("gracePeriodTicks", GRACE);
                    SessionService.Outcome outcome = FpvService.start(server, observer, rig.rcuId(), null, true);
                    check(outcome == SessionService.Outcome.OPENED, "the view did not open: " + outcome);
                    Session view = requireFpv(observer);
                    expectWaitingForRange("opened out of range", view);
                    check(FpvSignal.byId(FpvService.status(server, view).signal()) == FpvSignal.SIGNAL_LOST,
                            "the HUD is not told there is no signal");
                    expectNothingLoaded("opened out of range");
                })
                .thenExecuteAfter(SessionManager.RECONNECT_WINDOW_TICKS * 2, () -> {
                    expectWaitingForRange("long after the reconnection window", requireFpv(observer));
                    expectNothingLoaded("while waiting");
                    check(!LoadingTests.loaded(level, installed[0]), "the vehicle was loaded for a view with no signal");
                    moveTo(observer, origin, 400);
                })
                .thenWaitUntil(() -> check(requireFpv(observer).state() == SessionState.ACTIVE,
                        "back in range, the view is " + requireFpv(observer).state()))
                .thenExecute(() -> {
                    check(LoadingService.references().holderCount(installed[0].sublevelId()) == 1,
                            "the view in range holds no reference");
                    moveTo(observer, origin, 900);
                })
                .thenExecuteAfter(3, () -> {
                    expectWaitingForRange("left the range", requireFpv(observer));
                    check(LoadingService.references().holderTotal() == 0, "the reference was not given up");
                })
                .thenExecuteAfter(GRACE + 5, () -> expectNothingLoaded("after the grace period"))
                .thenExecuteAfter(SessionManager.RECONNECT_WINDOW_TICKS + 20, () -> {
                    expectWaitingForRange("long out of range", requireFpv(observer));
                    expectNothingLoaded("long out of range");
                    moveTo(observer, origin, 400);
                })
                .thenWaitUntil(() -> check(requireFpv(observer).state() == SessionState.ACTIVE,
                        "back a second time, the view is " + requireFpv(observer).state()))
                .thenExecute(() -> reset(server))
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "signal_pilot_leaves",
            timeoutTicks = 1500)
    public static void aPilotOutOfReachLetsTheVehicleGoAndTakesItBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        LoadingConfig.override("gracePeriodTicks", GRACE);
        BlockPos origin = new BlockPos(7700, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 100));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        helper.onEachTick(() -> {
            if (helper.getTick() % 10 == 3) {
                PilotActivity.heartbeat(server, pilot);
            }
        });

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenWaitUntil(() -> LifecycleScene.awaitInstalled(server, rig.rcuId()))
                .thenExecute(() -> {
                    PilotScene.startPilot(server, pilot, rig.rcuId());
                    check(LoadingService.references().holderCount(installed[0].sublevelId()) == 1,
                            "a pilot in range holds nothing");
                    // Only the mod's own loading keeps the vehicle from here on.
                    RcuScene.releaseHolds();
                })
                .thenExecuteAfter(20, () -> {
                    check(LoadingTests.loaded(level, installed[0]), "the vehicle unloaded under a pilot in range");
                    moveTo(pilot, origin, 600);
                })
                .thenExecuteAfter(3, () -> {
                    check(LoadingService.references().holderTotal() == 0, "an unreachable pilot kept its reference");
                    check(LoadingService.references().inGrace(installed[0].sublevelId()), "no grace period");
                })
                .thenExecuteAfter(GRACE + 5, () -> expectNothingLoaded("after the grace period"))
                .thenWaitUntil(() -> check(!LoadingTests.loaded(level, installed[0]), "waiting for the unload"))
                .thenExecuteAfter(SessionManager.RECONNECT_WINDOW_TICKS + 20, () -> {
                    expectWaitingForRange("a pilot out of reach",
                            sessionOf(SessionRegistry.pilot(), pilot).orElseThrow());
                    expectNothingLoaded("long out of reach");
                    moveTo(pilot, origin, 100);
                })
                .thenWaitUntil(() -> {
                    Session session = sessionOf(SessionRegistry.pilot(), pilot).orElseThrow();
                    check(session.state() == SessionState.ACTIVE, "back in range, the pilot is " + session.state());
                    check(LoadingTests.loaded(level, installed[0]), "waiting for the vehicle");
                })
                .thenExecute(() -> {
                    check(LoadingService.references().holderCount(installed[0].sublevelId()) == 1,
                            "the pilot did not take its reference back");
                    reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "signal_pilot_far",
            timeoutTicks = 1500)
    public static void aPilotOutOfReachOfAnUnloadedVehicleWaitsWithoutLoadingIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        BlockPos origin = new BlockPos(7800, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 600));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        helper.onEachTick(() -> {
            if (helper.getTick() % 10 == 3) {
                PilotActivity.heartbeat(server, pilot);
            }
        });

        LoadingTests.unload(PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle),
                        level, server, rig, installed)
                .thenExecute(() -> {
                    // Shorter than the wait below: a session that was loading would have been closed by it.
                    LoadingConfig.override("loadTimeoutTicks", 60);
                    Session session = PilotScene.startPilot(server, pilot, rig.rcuId());
                    expectWaitingForRange("started out of reach", session);
                    expectNothingLoaded("started out of reach");
                })
                .thenExecuteAfter(SessionManager.RECONNECT_WINDOW_TICKS + 20, () -> {
                    expectWaitingForRange("still out of reach",
                            sessionOf(SessionRegistry.pilot(), pilot).orElseThrow());
                    expectNothingLoaded("while waiting");
                    check(!LoadingTests.loaded(level, installed[0]), "the vehicle was loaded");
                    LoadingConfig.override("loadTimeoutTicks", 600);
                    moveTo(pilot, origin, 100);
                })
                .thenWaitUntil(() -> check(sessionOf(SessionRegistry.pilot(), pilot).orElseThrow().state()
                        == SessionState.ACTIVE, "back in range, waiting for the pilot"))
                .thenExecute(() -> reset(server))
                .thenSucceed();
    }

    /**
     * Not a requirement of the mod: records whether Sable gives a vehicle its velocity back when it reloads (plan A1,
     * task 7). It only fails when the vehicle does not come back.
     */
    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "signal_reload_velocity",
            timeoutTicks = 1500)
    public static void velocityAcrossAReloadIsRecorded(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        BlockPos origin = new BlockPos(7900, 160, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 100));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        // Sampled every tick, so the values are the last one before the unload and the first one after the reload.
        Vector3d before = new Vector3d();
        Vector3d after = new Vector3d();
        boolean[] unloaded = new boolean[1];
        boolean[] reloaded = new boolean[1];
        helper.onEachTick(() -> {
            if (installed[0] == null) {
                return;
            }
            if (!LoadingTests.loaded(level, installed[0])) {
                unloaded[0] = true;
            } else if (!unloaded[0]) {
                before.set(velocity(level, installed[0]));
            } else if (!reloaded[0]) {
                reloaded[0] = true;
                after.set(velocity(level, installed[0]));
            }
        });

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenWaitUntil(() -> LifecycleScene.awaitInstalled(server, rig.rcuId()))
                .thenExecute(() -> RcuScene.drive(level, installed[0], 8, origin.getY()))
                .thenExecuteAfter(2, RcuScene::releaseAll)
                .thenWaitUntil(() -> check(unloaded[0], "waiting for the unload"))
                .thenExecute(() -> {
                    level.save(null, true, false);
                    PilotScene.startPilot(server, pilot, rig.rcuId());
                })
                .thenWaitUntil(() -> check(reloaded[0], "waiting for the reload"))
                .thenExecute(() -> {
                    LoggerFactory.getLogger("create_rc.gametest").info(
                            "Velocity across a reload: {} before the unload, {} after the reload", before, after);
                    reset(server);
                })
                .thenSucceed();
    }

    private static Vector3d velocity(ServerLevel level, RcuScene.Vehicle vehicle) {
        var subLevel = RcuScene.loaded(level, vehicle);
        check(subLevel != null, "the vehicle is not loaded");
        return RigidBodyHandle.of(subLevel).getLinearVelocity(new Vector3d());
    }
}
