package com.radaeli.create_rc.session;

import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.loading.LoadingService;
import com.radaeli.create_rc.pairing.PairableItems;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.range.RemoteReach;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/**
 * Server-side validation for opening and reconnecting sessions. Every value comes from the server: the
 * player is the one on the connection, the RCU is read from the index, and the equipment is read from
 * the player's own inventory. Nothing the client says is accepted as proof of access.
 *
 * <p>This class only validates and opens sessions. A session on an installation that is ready is left in
 * CONNECTING for its caller to activate; one that must be loaded first is left in LOADING, and
 * {@code LoadingService} activates it once the installation is ready (phase 4). Pilot sessions are started
 * by {@code PilotActivity} (phase 3); FPV waits for phase 6.
 */
public final class SessionService {

    public enum Outcome {
        OPENED("message.create_rc.session.opened"),
        RECONNECTED("message.create_rc.session.reconnected"),
        NO_SESSION("message.create_rc.session.no_session"),
        NOT_INTERRUPTED("message.create_rc.session.not_interrupted"),
        WINDOW_EXPIRED("message.create_rc.session.window_expired"),
        UNKNOWN_RCU("message.create_rc.session.unknown_rcu"),
        DENIED("message.create_rc.session.denied"),
        UNSUPPORTED_EQUIPMENT("message.create_rc.session.unsupported_equipment"),
        NOT_PAIRED("message.create_rc.session.not_paired"),
        LIMIT_REACHED("message.create_rc.session.limit_reached"),
        DESTINATION_UNAVAILABLE("message.create_rc.session.destination_unavailable"),
        /** The installation is not loaded, and the administrator disabled remote loading. */
        LOADING_DISABLED("message.create_rc.session.loading_disabled"),
        /** The player, or the server, already keeps as many sublevels loaded as allowed (D08). */
        LOAD_LIMIT_REACHED("message.create_rc.session.load_limit_reached"),
        /** The installation has no sublevel. Static installations wait for the decision in D05. */
        STATIC_UNSUPPORTED("message.create_rc.session.static_unsupported"),
        /** The player already has a session on this installation; nothing was opened. */
        ALREADY_OPEN("message.create_rc.session.already_open"),
        /** The installation has no FPV camera to observe. */
        NO_CAMERA("message.create_rc.session.no_camera"),
        /** FPV needs the goggles worn: helmet slot, or a Curios goggles or head slot. */
        NO_GOGGLES("message.create_rc.session.no_goggles"),
        /** A territorial policy (FTB Chunks) does not let the player use the installation where it is. */
        PROTECTED("message.create_rc.session.protected");

        private final String translationKey;

        Outcome(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }
    }

    /** @param sessionId the session that was opened or reconnected, otherwise {@code null} */
    public record Result(Outcome outcome, @Nullable UUID sessionId) {
        public boolean succeeded() {
            return outcome == Outcome.OPENED || outcome == Outcome.RECONNECTED;
        }
    }

    private SessionService() {
    }

    /**
     * Opens a session for {@code intent}. The checks run in order: the installation exists, the player may
     * use it, the external policy allows it, the equipment is valid, the player is within its limits, and
     * the installation is ready.
     *
     * <p>A link that does not reach its installation still opens, but asks for no loading: an FPV view starts out of
     * range, and so does a pilot whose installation is not loaded.
     */
    public static Result open(MinecraftServer server, ServerPlayer player, UseIntent intent) {
        if (!intent.playerId().equals(player.getUUID())) {
            return new Result(Outcome.DENIED, null);
        }
        Outcome refusal = refusalFor(server, player, intent);
        if (refusal != null) {
            return new Result(refusal, null);
        }
        if (SessionRegistry.limitReached(intent.kind(), player.getUUID())) {
            return new Result(Outcome.LIMIT_REACHED, null);
        }
        RcuEntry entry = PermissionService.entry(server, intent.rcuId()).orElseThrow();
        boolean ready = RcuRegistry.isReady(server, entry);
        boolean reaches = reaches(server, player, intent);
        switch (reaches ? LoadingService.admit(server, player.getUUID(), entry, ready) : null) {
            case null -> {
                // Out of reach: nothing is loaded until the link returns.
            }
            case NOT_NEEDED -> {
                if (!ready) {
                    return new Result(Outcome.DESTINATION_UNAVAILABLE, null);
                }
            }
            case DISABLED -> {
                return new Result(Outcome.LOADING_DISABLED, null);
            }
            case PLAYER_LIMIT, GLOBAL_LIMIT -> {
                return new Result(Outcome.LOAD_LIMIT_REACHED, null);
            }
            case ADMITTED -> {
                // A reference is taken below, loaded or not, so the installation stays loaded while it moves.
            }
        }
        SessionManager manager = SessionRegistry.managerFor(intent.kind());
        long now = server.getTickCount();
        Session session = manager.open(intent, now);
        SessionRegistry.remember(session.id(), player);
        if (!reaches) {
            LoadingService.suspend(server, session);
            if (intent.kind() == SessionKind.FPV || !ready) {
                manager.loseRange(session.id(), now);
            }
        } else {
            LoadingService.attach(server, session, entry);
            if (!ready) {
                // Waits for the loader; LoadingService activates it once the installation is ready.
                manager.advance(session.id(), SessionState.LOADING, now);
            }
        }
        return new Result(Outcome.OPENED, session.id());
    }

    /**
     * Reconnects an interrupted session. The intent is checked again, so a revocation or a removed
     * controller that happened during the interruption closes the session instead of restoring it.
     */
    public static Result reconnect(MinecraftServer server, ServerPlayer player, UUID sessionId) {
        Optional<Session> found = SessionRegistry.pilot().find(sessionId)
                .or(() -> SessionRegistry.fpv().find(sessionId));
        if (found.isEmpty()) {
            return new Result(Outcome.NO_SESSION, null);
        }
        Session session = found.get();
        if (!session.intent().playerId().equals(player.getUUID())) {
            return new Result(Outcome.DENIED, null);
        }
        if (session.state() != SessionState.INTERRUPTED) {
            return new Result(Outcome.NOT_INTERRUPTED, null);
        }
        SessionRegistry.remember(sessionId, player);
        SessionManager manager = SessionRegistry.managerFor(session.intent().kind());
        Outcome refusal = refusalFor(server, player, session.intent());
        if (refusal != null) {
            manager.close(sessionId, closeReasonFor(refusal));
            return new Result(refusal, null);
        }
        long now = server.getTickCount();
        if (!manager.beginReconnect(sessionId, now)) {
            return new Result(Outcome.WINDOW_EXPIRED, null);
        }
        // Waiting for the destination is not a refusal: the session keeps trying until its timeout.
        manager.advance(sessionId, isReady(server, session.intent().rcuId()) ? SessionState.ACTIVE : SessionState.LOADING, now);
        return new Result(Outcome.RECONNECTED, sessionId);
    }

    /**
     * Checks that refuse a session for good, or {@code null} when the intent is still valid. A refusal closes
     * an existing session, so these are the checks whose failure means the intent is no longer valid. A
     * destination that is only not loaded yet is not one of them. Used again on every tick for open pilots.
     */
    @Nullable
    public static Outcome refusalFor(MinecraftServer server, ServerPlayer player, UseIntent intent) {
        Optional<RcuEntry> found = PermissionService.entry(server, intent.rcuId());
        if (found.isEmpty()) {
            return Outcome.UNKNOWN_RCU;
        }
        RcuEntry entry = found.get();
        // A spectator cannot start a session, and does not keep one by switching game mode.
        if (player.isSpectator()) {
            return Outcome.DENIED;
        }
        if (!PermissionService.mayUse(entry, player.getUUID())) {
            return Outcome.DENIED;
        }
        ServerLevel level = RcuRegistry.levelOf(server, entry);
        if (level != null && !PermissionService.serverRulesAllow(player, level, RcuRegistry.blockPosOf(entry))) {
            return Outcome.DENIED;
        }
        if (!PermissionService.claimsAllow(server, player, entry)) {
            return Outcome.PROTECTED;
        }
        if (intent.kind() == SessionKind.FPV) {
            // The diagnostic command needs no equipment (plan phase 5). Otherwise the goggles must be worn (helmet
            // slot, or a Curios slot when installed) and bound to this installation; no controller needed (PRD 10.2).
            if (intent.diagnostic()) {
                return null;
            }
            if (FpvGoggles.worn(player).isEmpty()) {
                return Outcome.NO_GOGGLES;
            }
            return intent.rcuId().equals(RcuRegistry.resolve(server, FpvGoggles.wornBinding(player)))
                    ? null : Outcome.NOT_PAIRED;
        }
        if (!PairableItems.holdsBindingTo(player, intent.rcuId(), id -> RcuRegistry.resolve(server, id))) {
            return Outcome.NOT_PAIRED;
        }
        return null;
    }

    /** Whether the link of {@code intent} reaches its installation from where the player is. */
    private static boolean reaches(MinecraftServer server, ServerPlayer player, UseIntent intent) {
        return intent.kind() == SessionKind.FPV
                ? !RemoteReach.fpvLink(server, player, intent.rcuId()).outOfRange()
                : RemoteReach.pilotReaches(server, player, intent.rcuId());
    }

    private static boolean isReady(MinecraftServer server, UUID rcuId) {
        return PermissionService.entry(server, rcuId)
                .map(entry -> RcuRegistry.isReady(server, entry))
                .orElse(false);
    }

    private static CloseReason closeReasonFor(Outcome refusal) {
        return switch (refusal) {
            case UNKNOWN_RCU -> CloseReason.RCU_DESTROYED;
            case DENIED -> CloseReason.ACCESS_REVOKED;
            case PROTECTED -> CloseReason.PROTECTED_AREA;
            default -> CloseReason.EQUIPMENT_REMOVED;
        };
    }
}
