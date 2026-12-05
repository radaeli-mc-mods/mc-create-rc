package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.control.LinkRevival;
import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlockEntity;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.InterruptCause;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionService;
import com.radaeli.create_rc.session.SessionState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Optional;
import java.util.UUID;

/**
 * Connects pilot sessions to the rest of the mod: the router of remote inputs, the redstone output of the
 * RCU, and the checks that must keep holding while a pilot is active.
 *
 * <p>Every tick, each active pilot is checked against the player's authority and controller. A pilot that
 * no longer has them is closed with its reason, and its inputs leave the networks in that same tick. A pilot
 * whose installation has been unloaded is interrupted; the client's next heartbeat reconnects it once the
 * installation is back. Interrupted and connecting sessions are validated when they reconnect, not here.
 *
 * <p>Server thread only.
 */
public final class PilotLink {
    /** The server in use. Set on every tick and whenever a pilot request arrives. */
    private static MinecraftServer server;

    private PilotLink() {
    }

    /** Connects to the session manager. Called once, from the mod constructor. */
    public static void register() {
        SessionRegistry.pilot().addListener(PilotLink::stateChanged);
    }

    static void attach(MinecraftServer current) {
        server = current;
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer current = event.getServer();
        server = current;
        check(current);
        RemoteSignalRouter.INSTANCE.tick(current);
        LinkRevival.tick();
    }

    /** The levels are going away with the server. Sessions are closed through the session registry first. */
    public static void onServerStopping() {
        RemoteSignalRouter.INSTANCE.clear();
        LinkRevival.clear();
        server = null;
    }

    /** Whether the RCU's installation is loaded and still carries its identity. */
    static boolean isReady(MinecraftServer current, UUID rcuId) {
        return PermissionService.entry(current, rcuId)
                .map(entry -> RcuRegistry.isReady(current, entry))
                .orElse(false);
    }

    private static void check(MinecraftServer current) {
        for (Session session : SessionRegistry.pilot().sessions()) {
            if (session.state() != SessionState.ACTIVE) {
                continue;
            }
            UUID id = session.id();
            UUID rcuId = session.intent().rcuId();
            ServerPlayer player = current.getPlayerList().getPlayer(session.intent().playerId());
            if (player == null) {
                // A player who is in the list is checked as they are now. Anyone else is the object that opened the session.
                player = SessionRegistry.holderOf(id).orElse(null);
            }
            if (player == null) {
                SessionRegistry.pilot().close(id, CloseReason.LOGOUT);
                continue;
            }
            Optional<CloseReason> ended = endReason(current, player, session);
            if (ended.isPresent()) {
                SessionRegistry.pilot().close(id, ended.get());
                continue;
            }
            if (!isReady(current, rcuId)) {
                SessionRegistry.pilot().interrupt(id, InterruptCause.DESTINATION_UNLOADED, current.getTickCount());
                continue;
            }
            // A split or merge can move the installation to another sublevel; the inputs follow it. The session is
            // also bound here when it became active before the index knew its sublevel (just after assembly).
            UUID playerId = session.intent().playerId();
            targetOf(current, rcuId).ifPresent(target -> RemoteSignalRouter.INSTANCE.bind(current, id, playerId, target));
        }
    }

    /** Why a pilot session must end, given what the player holds and is allowed to do now. */
    static Optional<CloseReason> endReason(MinecraftServer current, ServerPlayer player, Session session) {
        SessionService.Outcome refusal = SessionService.refusalFor(current, player, session.intent());
        if (refusal != null) {
            return Optional.of(reasonFor(refusal, player));
        }
        if (!session.intent().rcuId().equals(ActiveController.boundRcu(player))) {
            return Optional.of(replacementReason(player));
        }
        return Optional.empty();
    }

    private static CloseReason reasonFor(SessionService.Outcome refusal, ServerPlayer player) {
        return switch (refusal) {
            case UNKNOWN_RCU -> CloseReason.RCU_DESTROYED;
            case DENIED -> CloseReason.ACCESS_REVOKED;
            case NOT_PAIRED -> replacementReason(player);
            default -> CloseReason.EQUIPMENT_REMOVED;
        };
    }

    /** The controller in use is another one, or no controller is in use at all. */
    private static CloseReason replacementReason(ServerPlayer player) {
        return ActiveController.handOf(player) == ActiveControllerRule.Hand.NONE
                ? CloseReason.EQUIPMENT_REMOVED
                : CloseReason.ITEM_CHANGED;
    }

    /**
     * Keeps the router and the redstone output in step with each session. A session routes inputs only
     * while it is active, and the output follows whether any pilot of the installation is active.
     */
    private static void stateChanged(Session session, SessionState previous) {
        MinecraftServer current = server;
        if (current == null) {
            return;
        }
        UUID id = session.id();
        UUID rcuId = session.intent().rcuId();
        boolean wasActive = previous == SessionState.ACTIVE;
        boolean isActive = session.state() == SessionState.ACTIVE;
        if (isActive && !wasActive) {
            targetOf(current, rcuId).ifPresent(target ->
                    RemoteSignalRouter.INSTANCE.bind(current, id, session.intent().playerId(), target));
        } else if (wasActive && !isActive) {
            RemoteSignalRouter.INSTANCE.unbind(current, id);
        }
        if (wasActive != isActive) {
            refreshOutput(current, rcuId);
        }
    }

    /** The sublevel an RCU currently sits on, as a routing target. Empty for static installations. */
    static Optional<RemoteSignalRouter.Target> targetOf(MinecraftServer current, UUID rcuId) {
        return PermissionService.entry(current, rcuId).flatMap(entry -> {
            ServerLevel level = RcuRegistry.levelOf(current, entry);
            if (level == null || entry.sublevelId() == null) {
                return Optional.empty();
            }
            return Optional.of(new RemoteSignalRouter.Target(level.dimension(), entry.sublevelId()));
        });
    }

    /** Makes the neighbours of an RCU read its output again. Skipped when the block is not there any more. */
    private static void refreshOutput(MinecraftServer current, UUID rcuId) {
        PermissionService.entry(current, rcuId).ifPresent(entry -> {
            ServerLevel level = RcuRegistry.levelOf(current, entry);
            if (level == null) {
                return;
            }
            BlockPos pos = RcuRegistry.blockPosOf(entry);
            if (level.isLoaded(pos)
                    && level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit
                    && rcuId.equals(unit.rcuId())) {
                level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
            }
        });
    }
}
