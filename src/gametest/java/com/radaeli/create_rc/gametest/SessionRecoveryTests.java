package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.radaeli.create_rc.fpv.FpvService;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlockEntity;
import com.radaeli.create_rc.fpv.stream.RemoteViewTracker;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.loading.LoadingService;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.pilot.PilotLink;
import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuLocation;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.InterruptCause;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.LifecycleScene.expectClosed;
import static com.radaeli.create_rc.gametest.PilotScene.expectSignal;
import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * Phase 9: every way a session ends or recovers, and what it leaves behind (PRD 14 and 15): death, logout,
 * revocation, loading that never finishes, dimension changes, a failing stream and a restart. Each test has its
 * own batch, because {@link RcuScene} and {@link LoadingService} keep shared state.
 */
@PrefixGameTestTemplate(false)
public final class SessionRecoveryTests {
    private static final String TEMPLATE = "empty";

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_one_by_one",
            timeoutTicks = 600)
    public static void eachEndTakesOnlyItsOwnSessionAndNothingIsLeftAtTheLast(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        LoadingConfig.override("gracePeriodTicks", 20);
        PilotScene.Rig rig = PilotScene.Rig.at(level, new BlockPos(6000, 100, 8000));
        BlockPos stand = rig.origin().offset(0, 0, PilotScene.STANDOFF);
        ServerPlayer pilotA = PilotScene.pilot(level, stand);
        ServerPlayer pilotB = PilotScene.pilot(level, stand.offset(1, 0, 0));
        ServerPlayer watcherA = PilotScene.pilot(level, stand.offset(2, 0, 0));
        ServerPlayer watcherB = PilotScene.pilot(level, stand.offset(3, 0, 0));
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];
        Session[] pilots = new Session[2];
        Session[] watchers = new Session[2];
        PilotScene.Holding holding = new PilotScene.Holding();
        helper.onEachTick(() -> {
            LifecycleScene.heartbeats(server, pilotA, pilotB, watcherA, watcherB);
            holding.tick(helper.getTick());
        });

        PilotScene.build(helper.startSequence(), rig, pilotA, built -> vehicle[0] = built)
                .thenWaitUntil(() -> LifecycleScene.awaitInstalled(server, rig.rcuId()))
                .thenExecute(() -> {
                    pilots[0] = PilotScene.startPilot(server, pilotA, rig.rcuId());
                    pilots[1] = PilotScene.startPilot(server, pilotB, rig.rcuId());
                    // Pilot B also watches, which is what routes their controller.
                    LifecycleScene.view(server, pilotB, rig.rcuId());
                    LifecycleScene.view(server, pilotA, rig.rcuId());
                    watchers[0] = LifecycleScene.view(server, watcherA, rig.rcuId());
                    watchers[1] = LifecycleScene.view(server, watcherB, rig.rcuId());
                    holding.start(pilotA, 0);
                    holding.start(pilotB, 2);
                })
                .thenExecuteAfter(10, () -> {
                    NeoForge.EVENT_BUS.post(new LivingDeathEvent(pilotA, level.damageSources().generic()));
                    holding.clear();
                    expectClosed("the dead pilot", pilots[0], CloseReason.DEATH);
                    check(pilots[1].state() == SessionState.ACTIVE, "the other pilot ended too");
                    check(RemoteSignalRouter.INSTANCE.boundCount() == 1, "routes after a death");
                    holding.start(pilotB, 2);
                })
                .thenExecuteAfter(10, () -> {
                    expectSignal("the surviving pilot's input", 15,
                            PilotScene.receivedAt(vehicle[0], level, rig.inside()));
                    check(level.getBlockState(vehicle[0].plotUnit()).getValue(RemoteControlUnitBlock.POWERED),
                            "the output dropped with a pilot still there");

                    NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(watcherA));
                    expectClosed("the observer who logged out", watchers[0], CloseReason.LOGOUT);
                    check(watchers[1].state() == SessionState.ACTIVE, "the other observer ended too");

                    // Revocation: only the owner of the RCU may use it now, and pilot A owns it.
                    RcuRegistry.applyAccess(server, RcuScene.unit(level, vehicle[0].plotUnit()), AccessMode.PRIVATE,
                            Set.of());
                    PermissionService.reevaluate(server, rig.rcuId());
                    holding.clear();
                    expectClosed("the revoked pilot", pilots[1], CloseReason.ACCESS_REVOKED);
                    expectClosed("the revoked observer", watchers[1], CloseReason.ACCESS_REVOKED);
                    check(SessionRegistry.pilot().size() == 0, "pilots left: " + SessionRegistry.pilot().size());
                    check(RemoteSignalRouter.INSTANCE.boundCount() == 0, "a route is left");
                    expectSignal("no pilot, no input", 0, PilotScene.receivedAt(vehicle[0], level, rig.inside()));

                    // Late reports from clients that have not heard yet reopen nothing.
                    int open = SessionRegistry.all().size();
                    PilotActivity.heartbeat(server, pilotB);
                    FpvService.heartbeat(server, watcherB);
                    PilotActivity.stop(pilotB);
                    FpvService.stop(watcherB);
                    check(!SessionRegistry.pilot().close(pilots[1].id(), CloseReason.VOLUNTARY), "closed twice");
                    check(!SessionRegistry.pilot().advance(pilots[1].id(), SessionState.ACTIVE, server.getTickCount()),
                            "a late answer reopened a closed session");
                    check(SessionRegistry.all().size() == open, "a late report changed the sessions");
                    FpvService.stop(pilotA);
                })
                .thenExecuteAfter(25, () -> {
                    check(SessionRegistry.all().isEmpty(), "sessions left: " + SessionRegistry.all().size());
                    check(LoadingService.references().holderTotal() == 0, "a reference is left");
                    check(LoadingService.loader().requestCount() == 0, "a request is left");
                    check(LoadingService.loader().chunkTicketCount() == 0, "region tickets left");
                    check(LoadingService.loader().forceTicketCount() == 0, "force tickets left");
                    check(RemoteViewTracker.INSTANCE.viewerCount() == 0, "a viewer is left");
                    check(RemoteViewTracker.INSTANCE.viewTicketCount() == 0, "a view ticket is left");
                    holding.clear();
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_partial_loading",
            timeoutTicks = 600)
    public static void aSessionStillLoadingEndsWithItsReasonAndReleasesEverything(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        LoadingConfig.override("gracePeriodTicks", 10);
        LoadingConfig.override("loadTimeoutTicks", 60);
        // An installation recorded on a sublevel that does not exist, far from anything loaded.
        UUID rcu = UUID.randomUUID();
        UUID sublevel = UUID.randomUUID();
        BlockPos nowhere = new BlockPos(60000, 100, 60000);
        RcuRegistry.indexOf(server).put(new RcuEntry(rcu, null, AccessMode.PUBLIC, Set.of(),
                new RcuLocation(level.dimension().location().toString(), nowhere.getX(), nowhere.getY(),
                        nowhere.getZ()), sublevel));
        ServerPlayer pilot = PilotScene.pilot(level, new BlockPos(6100, 100, 8000));
        Session[] session = new Session[1];

        helper.startSequence()
                .thenExecute(() -> {
                    session[0] = PilotScene.startPilot(server, pilot, rcu);
                    check(session[0].state() == SessionState.LOADING, "the pilot is " + session[0].state());
                    check(LoadingService.references().isRequested(sublevel), "no reference while loading");
                })
                .thenExecuteAfter(3, () -> pilot.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY))
                .thenExecuteAfter(2, () -> {
                    expectClosed("a loading pilot without its controller", session[0], CloseReason.EQUIPMENT_REMOVED);
                    check(LoadingService.references().holderTotal() == 0, "it kept its reference");
                })
                .thenWaitUntil(() -> check(LoadingService.loader().requestCount() == 0, "waiting for the release"))
                .thenExecute(() -> {
                    check(LoadingService.loader().chunkTicketCount() == 0, "region tickets left");
                    session[0] = PilotScene.startPilot(server, pilot, rcu);
                })
                .thenWaitUntil(() -> check(session[0].state() == SessionState.CLOSED, "waiting for the load to fail"))
                .thenExecute(() -> {
                    CloseReason reason = session[0].closeReason().orElse(null);
                    check(reason == CloseReason.DESTINATION_LOST || reason == CloseReason.TIMEOUT,
                            "a load that never finishes ended with " + reason);
                })
                .thenExecuteAfter(20, () -> {
                    check(LoadingService.references().sublevels().isEmpty(), "a reference is left");
                    check(LoadingService.loader().requestCount() == 0, "a request is left");
                    check(LoadingService.loader().chunkTicketCount() == 0, "region tickets left");
                    check(RemoteSignalRouter.INSTANCE.boundCount() == 0, "a route is left");
                    RcuRegistry.indexOf(server).remove(rcu);
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_dimension",
            timeoutTicks = 600)
    public static void aDimensionChangeRestartsTheViewAndKeepsWhatItHolds(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        LoadingConfig.override("fpvLocalView", false); // this test is about the stream
        PilotScene.Rig rig = PilotScene.Rig.at(level, new BlockPos(6200, 100, 8000));
        ServerPlayer pilot = PilotScene.pilot(level, rig.origin().offset(0, 0, PilotScene.STANDOFF));
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];
        Session[] sessions = new Session[2];
        helper.onEachTick(() -> LifecycleScene.heartbeats(server, pilot));

        PilotScene.build(helper.startSequence(), rig, pilot, built -> vehicle[0] = built)
                .thenWaitUntil(() -> LifecycleScene.awaitInstalled(server, rig.rcuId()))
                .thenExecute(() -> {
                    sessions[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    sessions[1] = LifecycleScene.view(server, pilot, rig.rcuId());
                })
                .thenExecuteAfter(10, () -> {
                    check(RemoteSignalRouter.INSTANCE.isBound(sessions[0].id()), "the pilot is not routed");
                    NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(pilot, Level.OVERWORLD,
                            Level.NETHER));
                    check(sessions[1].state() == SessionState.INTERRUPTED
                                    && sessions[1].interruptCause().orElse(null) == InterruptCause.DIMENSION_CHANGED,
                            "the view was not interrupted: " + sessions[1].state());
                    check(!RemoteViewTracker.INSTANCE.isOpen(sessions[1].id()), "the stream carried on");
                    check(!RemoteSignalRouter.INSTANCE.isBound(sessions[0].id()),
                            "the extended range outlived the view");
                    check(LoadingService.references().holderCount(vehicle[0].sublevelId()) == 2,
                            "an interrupted session lost its reference");
                })
                .thenExecuteAfter(3, () -> {
                    check(sessions[1].state() == SessionState.ACTIVE, "the view did not come back: "
                            + sessions[1].state());
                    check(RemoteViewTracker.INSTANCE.isOpen(sessions[1].id()), "no stream after reconnecting");
                    check(RemoteSignalRouter.INSTANCE.isBound(sessions[0].id()), "the pilot was not routed again");
                    check(LoadingService.references().holderCount(vehicle[0].sublevelId()) == 2,
                            "reconnecting took another reference");
                    check(LoadingService.loader().requestCount() == 1, "requests");

                    NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerRespawnEvent(pilot, true));
                    check(sessions[1].state() == SessionState.INTERRUPTED, "a respawn did not restart the view");
                })
                .thenExecuteAfter(3, () -> {
                    check(sessions[1].state() == SessionState.ACTIVE, "the view did not come back after a respawn");

                    // A view that is over does not come back.
                    FpvService.stop(pilot);
                    NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(pilot, Level.NETHER,
                            Level.OVERWORLD));
                })
                .thenExecuteAfter(3, () -> {
                    check(SessionRegistry.fpv().size() == 0, "a closed view was reopened");
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_tracking",
            timeoutTicks = 600)
    public static void aFailingStreamIsRetriedAFewTimesThenGivenUp(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        PilotScene.Rig rig = PilotScene.Rig.at(level, new BlockPos(6300, 100, 8000));
        ServerPlayer observer = PilotScene.pilot(level, rig.origin().offset(0, 0, PilotScene.STANDOFF));
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];
        Session[] session = new Session[1];
        helper.onEachTick(() -> LifecycleScene.heartbeats(server, observer));

        var sequence = PilotScene.build(helper.startSequence(), rig, observer, built -> vehicle[0] = built)
                .thenWaitUntil(() -> LifecycleScene.awaitInstalled(server, rig.rcuId()))
                .thenExecute(() -> session[0] = LifecycleScene.view(server, observer, rig.rcuId()));
        for (int attempt = 0; attempt < FpvService.STREAM_RETRIES; attempt++) {
            sequence = sequence
                    .thenExecuteAfter(3, () -> {
                        check(session[0].state() == SessionState.ACTIVE, "the view is " + session[0].state());
                        FpvService.trackingFailed(server, session[0].id());
                        check(session[0].state() == SessionState.INTERRUPTED
                                        && session[0].interruptCause().orElse(null) == InterruptCause.TRACKING_LOST,
                                "a lost stream did not interrupt the view: " + session[0].state());
                        check(!RemoteViewTracker.INSTANCE.isOpen(session[0].id()), "the broken stream stayed open");
                    });
        }
        sequence
                .thenExecuteAfter(3, () -> {
                    check(session[0].state() == SessionState.ACTIVE, "the last retry did not come back");
                    FpvService.trackingFailed(server, session[0].id());
                    expectClosed("a view that keeps failing", session[0], CloseReason.DESTINATION_LOST);
                    FpvService.trackingFailed(server, session[0].id());
                })
                .thenExecuteAfter(3, () -> {
                    check(SessionRegistry.fpv().size() == 0, "the view was reopened");
                    check(RemoteViewTracker.INSTANCE.viewerCount() == 0, "a viewer is left");
                    check(RemoteViewTracker.INSTANCE.viewTicketCount() == 0, "a view ticket is left");
                    check(LoadingService.references().holderTotal() == 0, "a reference is left");
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_restart",
            timeoutTicks = 600)
    public static void aRestartKeepsTheBindingsAndAsksForANewUse(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        PilotScene.Rig rig = PilotScene.Rig.at(level, new BlockPos(6400, 100, 8000));
        ServerPlayer pilot = PilotScene.pilot(level, rig.origin().offset(0, 0, PilotScene.NEARBY));
        RcuScene.Vehicle[] vehicle = new RcuScene.Vehicle[1];

        PilotScene.build(helper.startSequence(), rig, pilot, built -> vehicle[0] = built)
                .thenWaitUntil(() -> LifecycleScene.awaitInstalled(server, rig.rcuId()))
                .thenExecute(() -> {
                    PilotScene.startPilot(server, pilot, rig.rcuId());
                    LifecycleScene.view(server, pilot, rig.rcuId());
                })
                .thenExecuteAfter(5, () -> {
                    // What the server does as it stops, for everything that outlives a single session.
                    SessionRegistry.clear();
                    PilotLink.onServerStopping();
                    FpvService.onServerStopping(server);
                    LoadingService.onServerStopping(server);
                })
                .thenExecuteAfter(30, () -> {
                    check(SessionRegistry.all().isEmpty(), "a session came back by itself");
                    check(LoadingService.loader().requestCount() == 0, "loading came back by itself");
                    check(LoadingService.loader().chunkTicketCount() == 0, "region tickets left");
                    check(LoadingService.loader().forceTicketCount() == 0, "force tickets left");
                    check(RemoteViewTracker.INSTANCE.viewerCount() == 0, "a viewer is left");
                    check(RemoteSignalRouter.INSTANCE.boundCount() == 0, "a route is left");
                    check(!level.getBlockState(vehicle[0].plotUnit()).getValue(RemoteControlUnitBlock.POWERED),
                            "the RCU stayed powered");
                    check(rig.rcuId().equals(RcuScene.heldBinding(pilot)), "the binding was lost");
                    LifecycleScene.entry(server, rig.rcuId());
                    check(PilotActivity.start(server, pilot) == SessionService.Outcome.OPENED,
                            "a new use was refused");
                    check(LoadingService.references().holderTotal() == 1, "the new use holds nothing");
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_stale_output",
            timeoutTicks = 200)
    public static void anRcuLeftPoweredWithoutAPilotIsSwitchedOff(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        BlockPos pos = new BlockPos(6500, 100, 8000);
        RcuScene.force(level, pos, 1);
        RcuScene.placeUnit(level, pos, null);

        helper.startSequence()
                .thenWaitUntil(() -> check(RcuScene.unitId(level, pos) != null, "identity not assigned yet"))
                // As a block saved while piloted comes back after a crash or a restart.
                .thenExecute(() -> level.setBlock(pos,
                        level.getBlockState(pos).setValue(RemoteControlUnitBlock.POWERED, true), 3))
                .thenExecuteAfter(RcuRegistry.SWEEP_INTERVAL_TICKS + 2, () -> {
                    check(!level.getBlockState(pos).getValue(RemoteControlUnitBlock.POWERED),
                            "the stale output was kept");
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "life_static_lost",
            timeoutTicks = 900)
    public static void aStaticViewEndsWhenItsInstallationIsNoLongerLoaded(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        LifecycleScene.reset(server);
        PilotScene.Rig rig = PilotScene.Rig.at(level, new BlockPos(6600, 100, 8000));
        BlockPos cameraPos = rig.origin().offset(0, 1, 1);
        ServerPlayer observer = PilotScene.pilot(level, rig.origin().offset(0, 0, PilotScene.STANDOFF));
        Session[] session = new Session[1];
        helper.onEachTick(() -> LifecycleScene.heartbeats(server, observer));

        helper.startSequence()
                .thenExecute(() -> rig.place(observer))
                .thenWaitUntil(() -> {
                    rig.awaitReady();
                    check(level.getBlockEntity(cameraPos) instanceof FpvCameraBlockEntity camera
                            && camera.cameraId() != null, "camera identity not assigned yet");
                })
                .thenExecute(() -> ((FpvCameraBlockEntity) level.getBlockEntity(cameraPos))
                        .setLinkedRcu(rig.rcuId()))
                .thenExecuteAfter(2, () -> {
                    session[0] = LifecycleScene.view(server, observer, rig.rcuId());
                    check(session[0].state() == SessionState.ACTIVE, "the static view is not active");
                    check(RemoteViewTracker.INSTANCE.viewTicketCount() == 0, "a static camera loads chunks");
                    // Whatever kept the installation loaded goes away; nothing of the mod may take its place.
                    RcuScene.releaseHolds();
                })
                .thenWaitUntil(() -> check(!level.isLoaded(rig.rcuPos()), "waiting for the chunk to unload"))
                .thenWaitUntil(() -> check(session[0].state() == SessionState.CLOSED,
                        "waiting for the view to give up: " + session[0].state()))
                .thenExecute(() -> {
                    expectClosed("a view of an unloaded installation", session[0], CloseReason.TIMEOUT);
                    check(LoadingService.loader().requestCount() == 0, "a static installation was force-loaded");
                    check(RemoteViewTracker.INSTANCE.viewerCount() == 0, "a viewer is left");
                    LifecycleScene.reset(server);
                })
                .thenSucceed();
    }
}
