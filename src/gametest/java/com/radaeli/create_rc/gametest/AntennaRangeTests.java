package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.FpvSignal;
import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.range.LinkRange;
import com.radaeli.create_rc.range.RangeSettings;
import com.radaeli.create_rc.range.RemoteReach;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.InterruptCause;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionManager;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;

import static com.radaeli.create_rc.gametest.PilotScene.expectSignal;
import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * The range of an installation comes from its antenna (phase 10): the extended pilot link and the FPV view both
 * stop at it, leaving the range lets go of the inputs at once and interrupts the view, and a change of antenna
 * counts on the next tick. Ranges are set small enough to test (700, 1000 and 1500 blocks, then 2000 for the last
 * tier); Create's own range is 256, and a held controller reaches twice that on its own, so every distance here is
 * beyond 512.
 */
@PrefixGameTestTemplate(false)
public final class AntennaRangeTests {
    private static final String TEMPLATE = "empty";
    private static final RangeSettings TEST_RANGES = new RangeSettings(700, 1000, 1500, false, 2000, 0.15, true);

    private AntennaRangeTests() {
    }

    /** Puts the pilot {@code distance} blocks from the rig's origin, in the dimension it is in. */
    private static void moveTo(ServerPlayer pilot, BlockPos origin, int distance) {
        pilot.setPos(origin.getX() + 0.5, origin.getY(), origin.getZ() + 0.5 + distance);
    }

    @Nullable
    private static Session fpvOf(ServerPlayer player) {
        return SessionRegistry.fpv().sessions().stream()
                .filter(session -> session.intent().playerId().equals(player.getUUID()))
                .findFirst().orElse(null);
    }

    private static Session requireFpv(ServerPlayer player) {
        Session session = fpvOf(player);
        check(session != null, "the player has no FPV session");
        return session;
    }

    private static void expectState(String what, Session session, SessionState state) {
        check(session.state() == state, what + ": the session is " + session.state() + ", expected " + state);
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "antenna_tiers",
            timeoutTicks = 1200)
    public static void eachAntennaTierReachesItsRangeAndASwapCountsAtOnce(GameTestHelper helper) {
        RcuScene.releaseAll();
        LoadingConfig.override("rangeSettings", TEST_RANGES);
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(7000, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 600));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin).withAntenna(1);
        PilotScene.Holding holding = new PilotScene.Holding().withHeartbeats(server);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    RemoteControlUnitBlockEntity unit = RcuScene.unit(level, installed[0].plotUnit());
                    check(unit.antennaTier() == 1, "the antenna did not travel with the block into the sublevel");
                    check(level.getBlockState(installed[0].plotUnit()).getValue(RemoteControlUnitBlock.ANTENNA) == 1,
                            "the block state lost the antenna in the sublevel");
                    PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                .thenWaitUntil(() -> expectSignal("tier 1, inside its 700 blocks", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> moveTo(pilot, origin, 800))
                .thenExecuteAfter(3, () -> {
                    expectSignal("tier 1, 800 blocks away: the input must go at once", 0,
                            PilotScene.receivedAt(installed[0], level, rig.inside()));
                    Session view = requireFpv(pilot);
                    expectState("the view out of range", view, SessionState.INTERRUPTED);
                    check(view.interruptCause().orElse(null) == InterruptCause.OUT_OF_RANGE,
                            "interrupted by " + view.interruptCause().orElse(null));
                })
                .thenExecute(() -> PilotScene.installAntenna(RcuScene.unit(level, installed[0].plotUnit()), 2))
                .thenWaitUntil(() -> {
                    check(RcuScene.entry(level, rig.rcuId()).antennaTier() == 2, "the index kept the old antenna");
                    expectSignal("tier 2, 800 of its 1000 blocks", 15, PilotScene.receivedAt(installed[0], level, rig.inside()));
                })
                .thenExecute(() -> moveTo(pilot, origin, 1100))
                .thenExecuteAfter(3, () -> expectSignal("tier 2, 1100 blocks away", 0,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> PilotScene.installAntenna(RcuScene.unit(level, installed[0].plotUnit()), 3))
                .thenWaitUntil(() -> expectSignal("tier 3, 1100 of its 1500 blocks", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> moveTo(pilot, origin, 1600))
                .thenExecuteAfter(3, () -> expectSignal("tier 3, 1600 blocks away", 0,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> PilotScene.installAntenna(RcuScene.unit(level, installed[0].plotUnit()), 4))
                .thenWaitUntil(() -> expectSignal("tier 4 (2000 blocks in this test), at 1600", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    check(RemoteReach.installationRange(server, rig.rcuId()).equals(LinkRange.blocks(2000)),
                            "the last tier is not the configured 2000 blocks");
                    holding.release(pilot);
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "antenna_removed",
            timeoutTicks = 800)
    public static void removingTheAntennaLeavesOnlyCreatesOwnRange(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(7100, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding().withHeartbeats(server);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        Session[] pilotSession = new Session[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    pilotSession[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                .thenWaitUntil(() -> expectSignal("with the unlimited antenna", 15,
                        PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> PilotScene.installAntenna(RcuScene.unit(level, installed[0].plotUnit()), 0))
                .thenExecuteAfter(3, () -> {
                    check(RcuScene.entry(level, rig.rcuId()).antennaTier() == 0, "the index kept the antenna");
                    check(level.getBlockState(installed[0].plotUnit()).getValue(RemoteControlUnitBlock.ANTENNA) == 0,
                            "the block state kept the antenna");
                    check(RemoteReach.installationRange(server, rig.rcuId()).isNone(), "a bare RCU still has a range");
                    expectSignal("antenna removed, 600 blocks away", 0, PilotScene.receivedAt(installed[0], level, rig.inside()));
                    Session view = requireFpv(pilot);
                    expectState("the view without an antenna", view, SessionState.INTERRUPTED);
                    check(view.interruptCause().orElse(null) == InterruptCause.OUT_OF_RANGE, "wrong interruption cause");
                    check(!RemoteSignalRouter.INSTANCE.isBound(pilotSession[0].id()), "the pilot is still routed");
                    check(pilotSession[0].state() == SessionState.ACTIVE, "removing the antenna ended the pilot");
                })
                .thenExecute(() -> moveTo(pilot, origin, 100))
                .thenWaitUntil(() -> expectState("back inside Create's own range", requireFpv(pilot), SessionState.ACTIVE))
                .thenExecuteAfter(10, () -> {
                    // In native range the view works again, but nothing is extended: the router stays out of it.
                    check(!RemoteSignalRouter.INSTANCE.isBound(pilotSession[0].id()),
                            "the extension is on without an antenna");
                    FpvPayloads.Status status = FpvService.status(server, requireFpv(pilot));
                    check(status.noAntenna(), "the status does not say that there is no antenna");
                    check(status.linkBars() == 4 && !status.linkWarning() && !status.outOfRange(),
                            "the native range at 100 blocks should be a full link");
                })
                .thenExecute(() -> {
                    holding.release(pilot);
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "antenna_dimensions",
            timeoutTicks = 800)
    public static void onlyAnUnlimitedAntennaReachesAnotherDimension(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        ServerLevel nether = server.getLevel(Level.NETHER);
        check(nether != null, "the test server has no nether");
        BlockPos origin = new BlockPos(7200, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding().withHeartbeats(server);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        helper.onEachTick(() -> holding.tick(helper.getTick()));

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenExecute(() -> {
                    PilotScene.startPilot(server, pilot, rig.rcuId());
                    holding.start(pilot, 0);
                })
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                .thenWaitUntil(() -> expectSignal("same dimension", 15, PilotScene.receivedAt(installed[0], level, rig.inside())))
                .thenExecute(() -> {
                    pilot.setServerLevel(nether);
                    pilot.setPos(0.5, 100, 0.5);
                    var position = RemoteReach.positionOf(server, pilot, rig.rcuId()).orElseThrow();
                    check(!position.sameDimension(), "the pilot is not in another dimension");
                })
                .thenExecuteAfter(5, () -> {
                    expectState("the unlimited antenna across dimensions", requireFpv(pilot), SessionState.ACTIVE);
                    check(RemoteReach.routes(server, pilot, rig.rcuId()), "the unlimited antenna does not route across dimensions");
                })
                // The administrator forbids crossing: the same antenna now stops at the dimension's edge.
                .thenExecute(() -> LoadingConfig.override("rangeSettings",
                        new RangeSettings(512, 2048, 4096, true, 16384, 0.15, false)))
                .thenExecuteAfter(3, () -> {
                    Session view = requireFpv(pilot);
                    expectState("unlimited, same dimension only", view, SessionState.INTERRUPTED);
                    check(view.interruptCause().orElse(null) == InterruptCause.OUT_OF_RANGE, "wrong interruption cause");
                    check(!RemoteReach.routes(server, pilot, rig.rcuId()), "the antenna crossed a dimension it may not");
                    check(RemoteReach.installationRange(server, rig.rcuId()).blocks() == Integer.MAX_VALUE,
                            "unlimited without crossing is not a range of this dimension");
                })
                // A range in blocks never crosses, whatever its size.
                .thenExecute(() -> {
                    LoadingConfig.override("rangeSettings", new RangeSettings(512, 2048, 4096, false, 1_000_000, 0.15, true));
                    SessionRegistry.fpv().closeWhere(session -> true, CloseReason.VOLUNTARY);
                })
                .thenExecuteAfter(2, () -> {
                    check(!RemoteReach.fpvLink(server, pilot, rig.rcuId()).quality().inRange(),
                            "a range in blocks reached another dimension");
                    check(FpvService.start(server, pilot, rig.rcuId(), null, true) == SessionService.Outcome.OPENED,
                            "the view did not open");
                    check(requireFpv(pilot).interruptCause().orElse(null) == InterruptCause.OUT_OF_RANGE,
                            "a view opened across dimensions without an unlimited antenna");
                })
                .thenExecute(() -> {
                    pilot.setServerLevel(level);
                    holding.release(pilot);
                    holding.clear();
                    RcuScene.releaseAll();
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "antenna_fpv_range",
            timeoutTicks = 1200)
    public static void anFpvViewOutOfRangeIsInterruptedResumesAndWaitsForTheLink(GameTestHelper helper) {
        RcuScene.releaseAll();
        LoadingConfig.override("rangeSettings", TEST_RANGES);
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(7300, 100, 3000);
        ServerPlayer observer = PilotScene.pilot(level, origin.offset(0, 0, 300));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin).withAntenna(1);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        helper.onEachTick(() -> {
            if (helper.getTick() % 10 == 3) {
                FpvService.heartbeat(server, observer);
            }
        });

        PilotScene.build(helper.startSequence(), rig, observer, vehicle -> installed[0] = vehicle)
                .thenWaitUntil(() -> PilotScene.awaitView(server, observer, rig.rcuId()))
                .thenExecute(() -> {
                    // 300 blocks: beyond Create's 256, well before the zone that starts at 595 of the antenna's 700.
                    FpvPayloads.Status status = FpvService.status(server, requireFpv(observer));
                    check(status.linkQuality() == 100 && status.linkBars() == 4 && !status.linkWarning()
                                    && !status.outOfRange() && !status.noAntenna(),
                            "a link at 300 of 700 blocks should be perfect: " + status);
                    moveTo(observer, origin, 650);
                })
                .thenExecuteAfter(2, () -> {
                    FpvPayloads.Status status = FpvService.status(server, requireFpv(observer));
                    check(status.linkWarning() && !status.outOfRange(), "650 of 700 blocks should warn: " + status);
                    check(status.linkQuality() > 0 && status.linkQuality() < 100, "the quality did not fall: " + status);
                    check(status.linkBars() >= 1 && status.linkBars() <= 3, "the bars did not fall: " + status);
                    expectState("inside the degradation zone", requireFpv(observer), SessionState.ACTIVE);
                    moveTo(observer, origin, 900);
                })
                .thenExecuteAfter(2, () -> {
                    Session view = requireFpv(observer);
                    expectState("beyond the antenna", view, SessionState.INTERRUPTED);
                    check(view.interruptCause().orElse(null) == InterruptCause.OUT_OF_RANGE, "wrong interruption cause");
                    FpvPayloads.Status status = FpvService.status(server, view);
                    check(status.outOfRange() && status.linkBars() == 0, "the status does not say out of range: " + status);
                    check(FpvSignal.byId(status.signal()).coversView(), "the signal screen is not up out of range");
                    moveTo(observer, origin, 300);
                })
                .thenWaitUntil(() -> expectState("back in range, inside the window", requireFpv(observer),
                        SessionState.ACTIVE))
                .thenExecute(() -> moveTo(observer, origin, 900))
                .thenExecuteAfter(SessionManager.RECONNECT_WINDOW_TICKS + 20, () -> {
                    // Out of range has no window: the view waits for the link (A1).
                    Session view = requireFpv(observer);
                    expectState("long out of range", view, SessionState.INTERRUPTED);
                    check(FpvSignal.byId(FpvService.status(server, view).signal()) == FpvSignal.SIGNAL_LOST,
                            "the HUD is not told there is no signal");
                    moveTo(observer, origin, 300);
                })
                .thenWaitUntil(() -> expectState("back in range, long after", requireFpv(observer),
                        SessionState.ACTIVE))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "antenna_native_view",
            timeoutTicks = 600)
    public static void withoutAnAntennaAViewBeyondCreatesRangeHasNoSignal(GameTestHelper helper) {
        RcuScene.releaseAll();
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        BlockPos origin = new BlockPos(7400, 100, 3000);
        ServerPlayer observer = PilotScene.pilot(level, origin.offset(0, 0, 600));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin).withAntenna(0);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];

        PilotScene.build(helper.startSequence(), rig, observer, vehicle -> installed[0] = vehicle)
                .thenWaitUntil(() -> LifecycleScene.awaitInstalled(server, rig.rcuId()))
                .thenExecute(() -> {
                    RcuEntry entry = RcuScene.entry(level, rig.rcuId());
                    check(entry.antennaTier() == 0, "a bare RCU has a tier in the index");
                    check(FpvService.start(server, observer, rig.rcuId(), null, true) == SessionService.Outcome.OPENED,
                            "the view did not open");
                    check(requireFpv(observer).interruptCause().orElse(null) == InterruptCause.OUT_OF_RANGE,
                            "a view had signal beyond Create's range without an antenna");
                    moveTo(observer, origin, 100);
                    check(FpvService.start(server, observer, rig.rcuId(), null, true) == SessionService.Outcome.OPENED,
                            "the view did not open inside Create's range");
                })
                .thenExecuteAfter(5, () -> {
                    FpvPayloads.Status status = FpvService.status(server, requireFpv(observer));
                    check(status.noAntenna(), "no-antenna flag missing");
                    expectState("inside native range", requireFpv(observer), SessionState.ACTIVE);
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }
}
