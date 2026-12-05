package com.radaeli.create_rc.gametest;

import com.radaeli.create_rc.rcu.AccessMode;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.InterruptCause;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionKind;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import com.radaeli.create_rc.session.UseIntent;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Set;
import java.util.UUID;

import static com.radaeli.create_rc.gametest.RcuScene.check;

/**
 * Session lifecycle through the game: what refuses a session, what ends one, and reconnection. Phases 3
 * and 4 are not in place, so an opened session stays CONNECTING until its timeout; the tests below use
 * that path. Each test has its own batch because {@link RcuScene} keeps shared session state.
 */
@PrefixGameTestTemplate(false)
public final class RcuSessionTests {
    private static final String TEMPLATE = "empty";

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "session_refusals", timeoutTicks = 200)
    public static void refusalsHappenBeforeAnySessionExists(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3260, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        ServerPlayer stranger = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        UUID[] rcu = new UUID[1];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, pos) != null, "identity not assigned yet");
                    rcu[0] = RcuScene.unitId(level, pos);
                })
                .thenExecute(() -> {
                    RcuRegistry.applyAccess(level.getServer(), RcuScene.unit(level, pos), AccessMode.PRIVATE, Set.of());

                    RcuScene.stand(stranger, pos);
                    RcuScene.hold(stranger, RcuScene.controller(rcu[0]));
                    SessionService.Outcome outcome = open(stranger, SessionKind.PILOT, rcu[0]);
                    check(outcome == SessionService.Outcome.DENIED, "a stranger opened a private RCU: " + outcome);

                    RcuScene.stand(owner, pos);
                    RcuScene.hold(owner, RcuScene.controller(null));
                    outcome = open(owner, SessionKind.PILOT, rcu[0]);
                    check(outcome == SessionService.Outcome.NOT_PAIRED, "an unpaired controller opened a session: " + outcome);

                    RcuScene.hold(owner, RcuScene.controller(rcu[0]));
                    outcome = open(owner, SessionKind.FPV, rcu[0]);
                    // A controller is not the equipment for FPV: the goggles must be worn.
                    check(outcome == SessionService.Outcome.NO_GOGGLES, "FPV was not refused: " + outcome);

                    outcome = open(owner, SessionKind.PILOT, UUID.randomUUID());
                    check(outcome == SessionService.Outcome.UNKNOWN_RCU, "an unknown RCU was not refused: " + outcome);

                    check(SessionRegistry.all().isEmpty(), "a refused request left a session behind");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "session_timeout", timeoutTicks = 400)
    public static void aSessionThatNeverConnectsTimesOut(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3270, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        UUID[] rcu = new UUID[1];
        Session[] session = new Session[1];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, pos) != null, "identity not assigned yet");
                    rcu[0] = RcuScene.unitId(level, pos);
                })
                .thenExecute(() -> {
                    RcuScene.stand(owner, pos);
                    RcuScene.hold(owner, RcuScene.controller(rcu[0]));
                    session[0] = openSession(owner, rcu[0]);
                    check(session[0].state() == SessionState.CONNECTING, "a new session did not start connecting");
                })
                .thenWaitUntil(() -> check(session[0].closeReason().isPresent(), "still connecting"))
                .thenExecute(() -> check(session[0].closeReason().orElseThrow() == CloseReason.TIMEOUT,
                        "the session closed for another reason: " + session[0].closeReason()))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "session_limit", timeoutTicks = 200)
    public static void aPlayerIsLimitedToTheProvisionalNumberOfSessions(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3280, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        UUID[] rcu = new UUID[1];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, pos) != null, "identity not assigned yet");
                    rcu[0] = RcuScene.unitId(level, pos);
                })
                .thenExecute(() -> {
                    RcuScene.stand(owner, pos);
                    RcuScene.hold(owner, RcuScene.controller(rcu[0]));
                    for (int i = 0; i < SessionRegistry.MAX_SESSIONS_PER_PLAYER; i++) {
                        openSession(owner, rcu[0]);
                    }
                    SessionService.Outcome over = open(owner, SessionKind.PILOT, rcu[0]);
                    check(over == SessionService.Outcome.LIMIT_REACHED,
                            "a session past the per-player limit was not refused: " + over);
                    check(SessionRegistry.pilot().countFor(owner.getUUID()) == SessionRegistry.MAX_SESSIONS_PER_PLAYER,
                            "the refused session was counted");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "session_logout", timeoutTicks = 200)
    public static void loggingOutEndsTheSession(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3290, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        UUID[] rcu = new UUID[1];
        Session[] session = new Session[1];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, pos) != null, "identity not assigned yet");
                    rcu[0] = RcuScene.unitId(level, pos);
                })
                .thenExecute(() -> {
                    RcuScene.stand(owner, pos);
                    RcuScene.hold(owner, RcuScene.controller(rcu[0]));
                    session[0] = openSession(owner, rcu[0]);
                    SessionRegistry.onPlayerLoggedOut(new PlayerEvent.PlayerLoggedOutEvent(owner));
                    check(session[0].closeReason().orElse(null) == CloseReason.LOGOUT,
                            "logging out did not end the session: " + session[0].closeReason());
                    check(SessionRegistry.all().isEmpty(), "a session survived the logout");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "session_rcu_broken", timeoutTicks = 200)
    public static void breakingTheRcuEndsItsSessions(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3300, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        UUID[] rcu = new UUID[1];
        Session[] session = new Session[1];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, pos) != null, "identity not assigned yet");
                    rcu[0] = RcuScene.unitId(level, pos);
                })
                .thenExecute(() -> {
                    RcuScene.stand(owner, pos);
                    RcuScene.hold(owner, RcuScene.controller(rcu[0]));
                    session[0] = openSession(owner, rcu[0]);
                })
                .thenExecute(() -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3))
                .thenWaitUntil(() -> check(session[0].closeReason().isPresent(), "breaking the RCU left its session open"))
                .thenExecute(() -> check(session[0].closeReason().orElseThrow() == CloseReason.RCU_DESTROYED,
                        "the session closed for another reason: " + session[0].closeReason()))
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    @GameTest(templateNamespace = RcuGameTestMod.MOD_ID, template = TEMPLATE, batch = "session_reconnect", timeoutTicks = 200)
    public static void anInterruptedSessionReconnectsOnlyWhileTheControllerIsStillPaired(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3310, 100, 3000);
        RcuScene.force(level, pos, 1);
        ServerPlayer owner = RcuScene.placer(level);
        RcuScene.placeUnit(level, pos, owner);
        UUID[] rcu = new UUID[1];
        Session[] session = new Session[1];

        helper.startSequence()
                .thenWaitUntil(() -> {
                    check(RcuScene.unitId(level, pos) != null, "identity not assigned yet");
                    rcu[0] = RcuScene.unitId(level, pos);
                })
                .thenExecute(() -> {
                    RcuScene.stand(owner, pos);
                    RcuScene.hold(owner, RcuScene.controller(rcu[0]));
                    session[0] = openSession(owner, rcu[0]);
                    long now = level.getServer().getTickCount();
                    check(SessionRegistry.pilot().advance(session[0].id(), SessionState.ACTIVE, now),
                            "a connected session did not become active");
                    check(SessionRegistry.pilot().interrupt(session[0].id(), InterruptCause.TRACKING_LOST, now),
                            "the session was not interrupted");
                })
                .thenExecute(() -> {
                    SessionService.Result result = SessionService.reconnect(level.getServer(), owner, session[0].id());
                    check(result.outcome() == SessionService.Outcome.RECONNECTED,
                            "a valid reconnect was refused: " + result.outcome());
                    check(session[0].state() == SessionState.ACTIVE,
                            "a reconnected session is not active: " + session[0].state());

                    // The controller is taken away during a second interruption: the session must close, not return.
                    RcuScene.hold(owner, RcuScene.controller(null));
                    check(SessionRegistry.pilot().interrupt(session[0].id(), InterruptCause.TRACKING_LOST,
                            level.getServer().getTickCount()), "the session was not interrupted again");
                })
                .thenExecute(() -> {
                    SessionService.Result result = SessionService.reconnect(level.getServer(), owner, session[0].id());
                    check(result.outcome() == SessionService.Outcome.NOT_PAIRED,
                            "a reconnect without the controller was not refused: " + result.outcome());
                    check(session[0].closeReason().orElse(null) == CloseReason.EQUIPMENT_REMOVED,
                            "the refused session was not closed for its equipment: " + session[0].closeReason());
                    check(SessionRegistry.all().isEmpty(), "a refused reconnect left a session behind");
                })
                .thenExecute(RcuScene::releaseAll)
                .thenSucceed();
    }

    private static SessionService.Outcome open(ServerPlayer player, SessionKind kind, UUID rcuId) {
        UseIntent intent = new UseIntent(kind, player.getUUID(), rcuId, null);
        return SessionService.open(player.getServer(), player, intent).outcome();
    }

    /** Opens a pilot session that must succeed, and returns it so the test can watch its state. */
    private static Session openSession(ServerPlayer player, UUID rcuId) {
        SessionService.Result result = SessionService.open(player.getServer(), player,
                new UseIntent(SessionKind.PILOT, player.getUUID(), rcuId, null));
        check(result.succeeded(), "the session was refused: " + result.outcome());
        return SessionRegistry.pilot().find(result.sessionId()).orElseThrow();
    }
}
