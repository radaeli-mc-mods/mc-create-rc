package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.InterruptCause;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionKind;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import com.radaeli.create_rc.session.UseIntent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Optional;
import java.util.UUID;

/**
 * Pilot sessions as the player experiences them: switching a controller on (a Linked Controller, a Tweaked
 * Controller when that mod is installed, or raising the worn transmitter) starts one, staying in use keeps it alive, and switching off ends it. Every decision is taken here on the server, from the
 * player's inventory and the RCU index. The client's report only says when to look.
 *
 * <p>Server thread only.
 */
public final class PilotActivity {
    private PilotActivity() {
    }

    /** Handles one report of the client's controller mode. */
    public static void handle(MinecraftServer server, ServerPlayer player, PilotActivityPayload payload) {
        switch (payload.action()) {
            case START -> feedback(player, start(server, player, payload.kind()));
            case HEARTBEAT -> heartbeat(server, player);
            case STOP -> stop(player);
        }
    }

    /**
     * Opens and activates a pilot session for the Linked Controller in use. Returns what happened, for feedback.
     */
    public static SessionService.Outcome start(MinecraftServer server, ServerPlayer player) {
        return start(server, player, ControllerKind.LINKED);
    }

    /**
     * Opens and activates a pilot session for the controller of {@code kind} in use; the client says which mode
     * it switched on. Starting a controller of another installation first ends the sessions of the previous one.
     */
    public static SessionService.Outcome start(MinecraftServer server, ServerPlayer player, ControllerKind kind) {
        PilotLink.attach(server);
        UUID playerId = player.getUUID();
        if (player.isSpectator()) {
            return SessionService.Outcome.DENIED;
        }
        UUID rcuId = kind == ControllerKind.TRANSMITTER
                ? TransmitterPilot.boundRcu(server, player)
                : RcuRegistry.resolve(server, ActiveController.boundRcu(player, kind));
        endPilotsExcept(playerId, rcuId);
        if (rcuId == null) {
            // An unbound controller keeps Create's behaviour; there is nothing to refuse.
            return SessionService.Outcome.NOT_PAIRED;
        }

        Optional<Session> existing = pilotFor(playerId, rcuId);
        if (existing.isPresent()) {
            renew(server, player, existing.get());
            return SessionService.Outcome.ALREADY_OPEN;
        }
        UseIntent intent = new UseIntent(SessionKind.PILOT, playerId, rcuId, null);
        SessionService.Outcome refusal = SessionService.refusalFor(server, player, intent);
        if (refusal != null) {
            return refusal;
        }
        Optional<RcuEntry> entry = PermissionService.entry(server, rcuId);
        if (entry.isEmpty() || entry.get().sublevelId() == null) {
            return SessionService.Outcome.STATIC_UNSUPPORTED;
        }
        SessionService.Result result = SessionService.open(server, player, intent);
        if (!result.succeeded()) {
            return result.outcome();
        }
        // A ready installation connects at once. Otherwise the session waits in LOADING, and LoadingService
        // activates it when the installation is ready; inputs are routed only from then on.
        if (PilotLink.isReady(server, rcuId)) {
            SessionRegistry.pilot().advance(result.sessionId(), SessionState.ACTIVE, server.getTickCount());
        }
        return SessionService.Outcome.OPENED;
    }

    /** Keeps every pilot session of the player alive, or reconnects the interrupted ones. */
    public static void heartbeat(MinecraftServer server, ServerPlayer player) {
        PilotLink.attach(server);
        for (Session session : SessionRegistry.pilot().sessions()) {
            if (session.intent().playerId().equals(player.getUUID())) {
                renew(server, player, session);
            }
        }
    }

    /** The player switched the controller off: every pilot session of the player ends now. */
    public static void stop(ServerPlayer player) {
        SessionRegistry.pilot().closeWhere(
                session -> session.intent().playerId().equals(player.getUUID()), CloseReason.VOLUNTARY);
    }

    /** Per-session part of a heartbeat, also used when a start finds a session that is already open. */
    private static void renew(MinecraftServer server, ServerPlayer player, Session session) {
        long now = server.getTickCount();
        UUID id = session.id();
        SessionRegistry.remember(id, player);
        switch (session.state()) {
            case ACTIVE -> SessionRegistry.pilot().touch(id, now);
            case INTERRUPTED -> {
                // Out of range, PilotLink reconnects it once the inputs reach the installation again.
                if (session.interruptCause().orElse(null) != InterruptCause.OUT_OF_RANGE) {
                    SessionService.reconnect(server, player, id);
                }
            }
            case CONNECTING, LOADING, RECONNECTING -> {
                if (PilotLink.isReady(server, session.intent().rcuId())) {
                    SessionRegistry.pilot().advance(id, SessionState.ACTIVE, now);
                }
            }
            case CLOSED -> {
                // Closed sessions are removed from their manager; nothing to renew.
            }
        }
    }

    private static void endPilotsExcept(UUID playerId, UUID keep) {
        SessionRegistry.pilot().closeWhere(
                session -> session.intent().playerId().equals(playerId) && !session.intent().rcuId().equals(keep),
                CloseReason.ITEM_CHANGED);
    }

    private static Optional<Session> pilotFor(UUID playerId, UUID rcuId) {
        return SessionRegistry.pilot().sessions().stream()
                .filter(session -> session.intent().playerId().equals(playerId)
                        && session.intent().rcuId().equals(rcuId))
                .findFirst();
    }

    /** Says what happened, except for outcomes that the player would only see as noise. */
    private static void feedback(ServerPlayer player, SessionService.Outcome outcome) {
        if (outcome == SessionService.Outcome.NOT_PAIRED || outcome == SessionService.Outcome.ALREADY_OPEN) {
            return;
        }
        player.displayClientMessage(Component.translatable(outcome.translationKey()), true);
    }
}
