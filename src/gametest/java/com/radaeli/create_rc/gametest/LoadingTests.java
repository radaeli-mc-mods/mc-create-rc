package com.radaeli.create_rc.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.radaeli.create_rc.loading.LoadReferences;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.loading.LoadingService;
import com.radaeli.create_rc.loading.SublevelLoader;
import com.radaeli.create_rc.pilot.PilotActivity;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionKind;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import com.radaeli.create_rc.session.UseIntent;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.radaeli.create_rc.gametest.PilotScene.expectSignal;
import static com.radaeli.create_rc.gametest.PilotScene.receivedAt;
import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * On-demand loading (phase 4): a session keeps its sublevel loaded, loads it when it is not, shares one request
 * between sessions, releases after a grace period, and respects the quotas. Each test has its own batch because
 * {@link RcuScene} and {@link LoadingService} keep shared state, and each starts and ends by clearing both and
 * the configuration overrides.
 */
@PrefixGameTestTemplate(false)
public final class LoadingTests {
    private static final String TEMPLATE = "empty";

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "loading_unloaded",
            timeoutTicks = 1500)
    public static void aPilotOnAnUnloadedSublevelWaitsThenConnectsOnceItLoads(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        BlockPos origin = new BlockPos(4000, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        PilotScene.Holding holding = new PilotScene.Holding();
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        Session[] session = new Session[1];
        boolean[] routedWhileWaiting = new boolean[1];
        helper.onEachTick(() -> {
            holding.tick(helper.getTick());
            if (session[0] != null && session[0].state() != SessionState.ACTIVE
                    && RemoteSignalRouter.INSTANCE.isBound(session[0].id())) {
                routedWhileWaiting[0] = true;
            }
        });

        unload(PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle),
                level, server, rig, installed)
                .thenExecute(() -> {
                    check(LoadingService.loader().requestCount() == 0, "a request outlived its sessions");
                    session[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    check(session[0].state() == SessionState.LOADING,
                            "the pilot on an unloaded sublevel is " + session[0].state());
                    check(!RemoteSignalRouter.INSTANCE.isBound(session[0].id()), "inputs routed before ACTIVE");
                    check(LoadingService.references().isRequested(installed[0].sublevelId()),
                            "the session holds no reference");
                })
                .thenWaitUntil(() -> check(session[0].state() == SessionState.ACTIVE,
                        "waiting for the sublevel to load; the pilot is " + session[0].state()
                                + ", the loader " + LoadingService.loader().state(installed[0].sublevelId())))
                .thenExecute(() -> check(!RemoteSignalRouter.INSTANCE.isBound(session[0].id()),
                        "an ACTIVE pilot without FPV is routed"))
                // The FPV view is what extends the controller's range to the installation.
                .thenWaitUntil(() -> PilotScene.awaitView(server, pilot, rig.rcuId()))
                .thenExecute(() -> {
                    check(loaded(level, installed[0]), "ACTIVE, yet the sublevel is not loaded");
                    check(LoadingService.loader().state(installed[0].sublevelId()) == SublevelLoader.State.LOADED,
                            "the loader is " + LoadingService.loader().state(installed[0].sublevelId()));
                    check(LoadingService.loader().forceTicketCount() == 1, "no force ticket on the loaded sublevel");
                    check(RemoteSignalRouter.INSTANCE.isBound(session[0].id()), "an ACTIVE pilot in FPV is not routed");
                    check(!routedWhileWaiting[0], "inputs were routed while the session was not ACTIVE");
                    holding.start(pilot, 0);
                })
                .thenExecuteAfter(10, () -> {
                    expectSignal("input after loading", 15, receivedAt(installed[0], level, rig.inside()));
                    holding.release(pilot);
                    PilotActivity.stop(pilot);
                    holding.clear();
                    reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "loading_shared",
            timeoutTicks = 600)
    public static void sessionsOnTheSameSublevelShareOneRequestUntilTheGracePeriodEnds(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        LoadingConfig.override("gracePeriodTicks", 20);
        BlockPos origin = new BlockPos(4040, 100, 3000);
        ServerPlayer first = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        ServerPlayer second = PilotScene.pilot(level, origin.offset(1, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];

        PilotScene.build(helper.startSequence(), rig, first, vehicle -> installed[0] = vehicle)
                .thenWaitUntil(() -> awaitInstalled(server, rig))
                .thenExecute(() -> {
                    PilotScene.startPilot(server, first, rig.rcuId());
                    PilotScene.startPilot(server, second, rig.rcuId());
                    UUID id = installed[0].sublevelId();
                    check(LoadingService.references().holderCount(id) == 2, "two sessions, "
                            + LoadingService.references().holderCount(id) + " holders");
                })
                .thenWaitUntil(() -> check(LoadingService.loader().state(installed[0].sublevelId())
                        == SublevelLoader.State.LOADED, "waiting for the loader"))
                .thenExecute(() -> {
                    SublevelLoader loader = LoadingService.loader();
                    check(loader.requestCount() == 1, "one sublevel, " + loader.requestCount() + " requests");
                    check(loader.forceTicketCount() == 1, "force tickets: " + loader.forceTicketCount());
                    check(loader.chunkTicketCount() >= 1, "no region ticket");
                    check(command(server, "create_rc loading") == 1, "the diagnostic does not list the sublevel");
                    PilotActivity.stop(first);
                    check(LoadingService.references().holderCount(installed[0].sublevelId()) == 1,
                            "closing one of two sessions did not leave one holder");
                    check(!LoadingService.references().inGrace(installed[0].sublevelId()), "grace started too early");
                    check(loader.requestCount() == 1, "the request ended with a session still open");
                    PilotActivity.stop(second);
                    check(LoadingService.references().inGrace(installed[0].sublevelId()),
                            "closing the last session did not start the grace period");
                    check(loader.requestCount() == 1 && loader.forceTicketCount() == 1,
                            "tickets were dropped before the grace period ended");
                })
                // A session that starts during the grace period cancels the release.
                .thenExecuteAfter(5, () -> {
                    PilotScene.startPilot(server, first, rig.rcuId());
                    check(!LoadingService.references().inGrace(installed[0].sublevelId()),
                            "a new session did not cancel the grace period");
                })
                .thenExecuteAfter(40, () -> {
                    check(LoadingService.loader().requestCount() == 1, "the request ended under an open session");
                    PilotActivity.stop(first);
                })
                .thenWaitUntil(() -> check(LoadingService.loader().requestCount() == 0,
                        "waiting for the grace period to end"))
                .thenExecute(() -> {
                    SublevelLoader loader = LoadingService.loader();
                    check(loader.chunkTicketCount() == 0, "region tickets left: " + loader.chunkTicketCount());
                    check(loader.forceTicketCount() == 0, "force tickets left: " + loader.forceTicketCount());
                    check(LoadingService.references().sublevels().isEmpty(), "a reference outlived the grace period");
                    reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "loading_player_quota",
            timeoutTicks = 400)
    public static void thePerPlayerQuotaRefusesASecondSublevelWithoutLeavingASession(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        LoadingConfig.override("maxSublevelsPerPlayer", 1);
        BlockPos originA = new BlockPos(4080, 100, 3000);
        BlockPos originB = new BlockPos(4110, 100, 3000);
        ServerPlayer owner = PilotScene.pilot(level, originA.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rigA = PilotScene.Rig.at(level, originA);
        PilotScene.Rig rigB = PilotScene.Rig.at(level, originB);

        twoRigs(helper.startSequence(), rigA, rigB, owner, server)
                .thenExecute(() -> {
                    RcuScene.hold(owner, PilotScene.controller(rigA.rcuId()));
                    owner.setItemInHand(InteractionHand.OFF_HAND, PilotScene.controller(rigB.rcuId()));
                    check(open(server, owner, rigA.rcuId()) == SessionService.Outcome.OPENED, "the first was refused");
                    SessionService.Outcome second = open(server, owner, rigB.rcuId());
                    check(second == SessionService.Outcome.LOAD_LIMIT_REACHED, "the second was " + second);
                    check(SessionRegistry.all().size() == 1, "a refused session was left behind");
                    check(LoadingService.references().sublevels().size() == 1, "the refusal took a reference");
                    // A second session on the sublevel the player already holds is not a new sublevel.
                    check(open(server, owner, rigA.rcuId()) == SessionService.Outcome.OPENED,
                            "the same sublevel was refused");
                })
                .thenWaitUntil(() -> check(LoadingService.loader().requestCount() == 1,
                        "requests: " + LoadingService.loader().requestCount()))
                .thenExecute(() -> reset(server))
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "loading_global_quota",
            timeoutTicks = 400)
    public static void theGlobalQuotaCountsEachSublevelOnce(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        LoadingConfig.override("maxSublevelsGlobal", 1);
        BlockPos originA = new BlockPos(4140, 100, 3000);
        BlockPos originB = new BlockPos(4170, 100, 3000);
        ServerPlayer owner = PilotScene.pilot(level, originA.offset(0, 0, PilotScene.STANDOFF));
        ServerPlayer other = PilotScene.pilot(level, originA.offset(1, 0, PilotScene.STANDOFF));
        PilotScene.Rig rigA = PilotScene.Rig.at(level, originA);
        PilotScene.Rig rigB = PilotScene.Rig.at(level, originB);

        twoRigs(helper.startSequence(), rigA, rigB, owner, server)
                .thenExecute(() -> {
                    RcuScene.hold(owner, PilotScene.controller(rigA.rcuId()));
                    RcuScene.hold(other, PilotScene.controller(rigA.rcuId()));
                    other.setItemInHand(InteractionHand.OFF_HAND, PilotScene.controller(rigB.rcuId()));
                    check(open(server, owner, rigA.rcuId()) == SessionService.Outcome.OPENED, "the first was refused");
                    check(open(server, other, rigA.rcuId()) == SessionService.Outcome.OPENED,
                            "a second player on the same sublevel was refused");
                    SessionService.Outcome third = open(server, other, rigB.rcuId());
                    check(third == SessionService.Outcome.LOAD_LIMIT_REACHED, "another sublevel was " + third);
                    check(SessionRegistry.all().size() == 2, "sessions: " + SessionRegistry.all().size());
                    check(LoadingService.references().holderTotal() == 2, "holders: "
                            + LoadingService.references().holderTotal());
                    check(LoadingService.references().sublevels().size() == 1, "sublevels requested: "
                            + LoadingService.references().sublevels().size());
                    check(LoadingService.references().admission(owner.getUUID(), UUID.randomUUID(), 2, 1)
                            == LoadReferences.Admission.GLOBAL_LIMIT, "the limit does not apply to new sublevels");
                })
                .thenExecute(() -> reset(server))
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "loading_logout",
            timeoutTicks = 600)
    public static void loggingOutReleasesTheReferenceAndStartsTheGracePeriod(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        LoadingConfig.override("gracePeriodTicks", 20);
        BlockPos origin = new BlockPos(4200, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];
        Session[] session = new Session[1];

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle)
                .thenWaitUntil(() -> awaitInstalled(server, rig))
                .thenExecute(() -> {
                    session[0] = PilotScene.startPilot(server, pilot, rig.rcuId());
                    check(LoadingService.references().holderCount(installed[0].sublevelId()) == 1,
                            "a ready sublevel took no reference");
                })
                .thenWaitUntil(() -> check(LoadingService.loader().state(installed[0].sublevelId())
                        == SublevelLoader.State.LOADED, "waiting for the loader"))
                .thenExecute(() -> {
                    SessionRegistry.onPlayerLoggedOut(new PlayerEvent.PlayerLoggedOutEvent(pilot));
                    check(session[0].closeReason().orElse(null) == CloseReason.LOGOUT, "the session did not close");
                    check(LoadingService.references().holderCount(installed[0].sublevelId()) == 0,
                            "the reference outlived the logout");
                    check(LoadingService.references().inGrace(installed[0].sublevelId()), "no grace period");
                })
                .thenWaitUntil(() -> check(LoadingService.loader().requestCount() == 0,
                        "waiting for the grace period to end"))
                .thenExecute(() -> {
                    check(LoadingService.loader().forceTicketCount() == 0, "a force ticket outlived the logout");
                    check(LoadingService.loader().chunkTicketCount() == 0, "region tickets outlived the logout");
                    reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "loading_disabled",
            timeoutTicks = 1500)
    public static void disablingRemoteLoadingRefusesAnUnloadedSublevelButNotALoadedOne(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        BlockPos origin = new BlockPos(4240, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);
        RcuScene.Vehicle[] installed = new RcuScene.Vehicle[1];

        unload(PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> installed[0] = vehicle),
                level, server, rig, installed)
                .thenExecute(() -> {
                    LoadingConfig.override("remoteLoading", false);
                    RcuScene.hold(pilot, PilotScene.controller(rig.rcuId()));
                    SessionService.Outcome outcome = PilotActivity.start(server, pilot);
                    check(outcome == SessionService.Outcome.LOADING_DISABLED, "the start gave " + outcome);
                    check(SessionRegistry.all().isEmpty(), "a refused start left a session");
                    check(LoadingService.loader().requestCount() == 0, "a refused start made a request");
                    check(LoadingService.references().sublevels().isEmpty(), "a refused start took a reference");
                    reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "loading_disabled_ready",
            timeoutTicks = 400)
    public static void withRemoteLoadingDisabledALoadedSublevelStillConnectsWithoutARequest(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        LoadingConfig.override("remoteLoading", false);
        BlockPos origin = new BlockPos(4280, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, PilotScene.STANDOFF));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);

        PilotScene.build(helper.startSequence(), rig, pilot, vehicle -> { })
                .thenWaitUntil(() -> awaitInstalled(server, rig))
                .thenExecute(() -> {
                    Session session = PilotScene.startPilot(server, pilot, rig.rcuId());
                    check(session.state() == SessionState.ACTIVE, "the pilot is " + session.state());
                    check(LoadingService.references().sublevels().isEmpty(), "disabled loading took a reference");
                    check(LoadingService.loader().requestCount() == 0, "disabled loading made a request");
                    PilotActivity.stop(pilot);
                    reset(server);
                })
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "loading_static",
            timeoutTicks = 300)
    public static void aStaticInstallationNeverCreatesARequest(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        reset(server);
        BlockPos origin = new BlockPos(4320, 100, 3000);
        ServerPlayer pilot = PilotScene.pilot(level, origin.offset(0, 0, 100));
        PilotScene.Rig rig = PilotScene.Rig.at(level, origin);

        helper.startSequence()
                .thenExecute(() -> rig.place(pilot))
                .thenWaitUntil(rig::awaitReady)
                .thenExecute(() -> {
                    RcuScene.hold(pilot, PilotScene.controller(rig.rcuId()));
                    RcuEntry entry = RcuScene.entry(level, rig.rcuId());
                    check(entry != null && entry.sublevelId() == null, "the rig is not static");
                    check(LoadingService.admit(server, pilot.getUUID(), entry, true)
                            == LoadingService.Admission.NOT_NEEDED, "a static installation needed loading");
                    check(PilotActivity.start(server, pilot) == SessionService.Outcome.STATIC_UNSUPPORTED,
                            "the pilot was not refused");
                    // The generic service still opens a session on it; it must not take a reference either.
                    check(open(server, pilot, rig.rcuId()) == SessionService.Outcome.OPENED, "no session opened");
                    check(LoadingService.references().holderTotal() == 0, "a static session took a reference");
                    check(LoadingService.references().sublevels().isEmpty(), "a static session requested a sublevel");
                })
                .thenExecuteAfter(5, () -> {
                    check(LoadingService.loader().requestCount() == 0, "a static installation made a request");
                    check(LoadingService.loader().chunkTicketCount() == 0, "a static installation got tickets");
                    reset(server);
                })
                .thenSucceed();
    }

    /** Both rigs placed, assembled and indexed as sublevel installations. */
    private static GameTestSequence twoRigs(GameTestSequence sequence, PilotScene.Rig a, PilotScene.Rig b,
                                            ServerPlayer owner, MinecraftServer server) {
        return sequence
                .thenExecute(() -> {
                    a.place(owner);
                    b.place(owner);
                })
                .thenWaitUntil(() -> {
                    a.awaitReady();
                    b.awaitReady();
                })
                .thenExecuteAfter(5, () -> {
                    a.assemble();
                    b.assemble();
                })
                .thenWaitUntil(() -> {
                    awaitInstalled(server, a);
                    awaitInstalled(server, b);
                });
    }

    /**
     * Steps that leave an assembled rig unloaded: wait until its last chunk is recorded, drop the forced chunks
     * and the fixture's force ticket, wait for Sable to unload the sublevel, and save the level so the sublevel
     * can be found in storage.
     */
    private static GameTestSequence unload(GameTestSequence sequence, ServerLevel level, MinecraftServer server,
                                            PilotScene.Rig rig, RcuScene.Vehicle[] installed) {
        return sequence
                .thenWaitUntil(() -> {
                    check(installed[0] != null, "waiting for the assembly");
                    awaitInstalled(server, rig);
                    check(RcuRegistry.lastChunk(server, installed[0].sublevelId()).isPresent(),
                            "waiting for the index to record the sublevel's chunk");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenWaitUntil(() -> check(!loaded(level, installed[0]) && !isReady(server, rig),
                        "waiting for the sublevel to unload"))
                .thenExecute(() -> level.save(null, true, false));
    }

    private static void awaitInstalled(MinecraftServer server, PilotScene.Rig rig) {
        RcuEntry entry = RcuRegistry.indexOf(server).find(rig.rcuId()).orElse(null);
        check(entry != null && entry.sublevelId() != null, "the installation is not on a sublevel yet");
        check(RcuRegistry.isReady(server, entry), "the installation is not ready yet");
    }

    private static boolean isReady(MinecraftServer server, PilotScene.Rig rig) {
        RcuEntry entry = RcuRegistry.indexOf(server).find(rig.rcuId()).orElse(null);
        return entry != null && RcuRegistry.isReady(server, entry);
    }

    private static boolean loaded(ServerLevel level, RcuScene.Vehicle vehicle) {
        return SubLevelContainer.getContainer(level).getSubLevel(vehicle.sublevelId()) instanceof ServerSubLevel sub
                && !sub.isRemoved();
    }

    /** Runs a command as the server console, which may use operator commands. */
    private static int command(MinecraftServer server, String command) {
        try {
            return server.getCommands().getDispatcher().execute(command, server.createCommandSourceStack());
        } catch (CommandSyntaxException syntax) {
            throw new GameTestAssertException("command rejected: " + command + " (" + syntax.getMessage() + ")");
        }
    }

    private static SessionService.Outcome open(MinecraftServer server, ServerPlayer player, UUID rcu) {
        return SessionService.open(server, player, new UseIntent(SessionKind.PILOT, player.getUUID(), rcu, null))
                .outcome();
    }

    /** Clears the fixture, the sessions, every loading request and the configuration overrides. */
    private static void reset(MinecraftServer server) {
        RcuScene.releaseAll();
        LoadingConfig.clearOverrides();
        LoadingService.onServerStopping(server);
    }
}
