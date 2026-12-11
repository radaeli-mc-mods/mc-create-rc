package com.radaeli.create_rc.pilot;

import com.radaeli.create_rc.control.LinkRevival;
import com.radaeli.create_rc.control.RemoteSignalRouter;
import com.radaeli.create_rc.loading.LoadingService;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.range.RemoteReach;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.rcu.RemoteControlUnitBlock;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.UUID;

/**
 * Connects pilot sessions to the rest of the mod: the router of remote inputs, the redstone output of the
 * RCU, and the checks that must keep holding while a pilot is active.
 *
 * <p>An active pilot is routed only while the extended range reaches its installation ({@link RemoteReach}):
 * the player must also have an active FPV view of it, and the setup's range must cover the distance. Otherwise
 * the controller keeps Create's native range. The route is checked every tick and whenever an FPV session of
 * the player changes state; leaving it recomputes the receivers at once, so no input stays behind.
 *
 * <p>Every tick, each pilot is checked against the player's authority and controller, whatever its state, so
 * that one still loading or interrupted does not keep a vehicle loaded for a player who gave it up. A pilot
 * that no longer has them is closed with its reason, and its inputs leave the networks in that same tick. A pilot
 * whose inputs no longer reach its installation, by Create's native range or through the view, holds no loading
 * reference until they do. An active pilot whose installation has been unloaded is interrupted; the client's next heartbeat reconnects it
 * once the installation is back.
 *
 * <p>Server thread only.
 */
public final class PilotLink {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc.range");

    /** The server in use. Set on every tick and whenever a pilot request arrives. */
    private static MinecraftServer server;

    private PilotLink() {
    }

    /** Connects to the session manager. Called once, from the mod constructor. */
    public static void register() {
        SessionRegistry.pilot().addListener(PilotLink::stateChanged);
        SessionRegistry.fpv().addListener((session, previous) -> fpvChanged(session.intent().playerId()));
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
            followReach(current, player, session);
            if (session.state() != SessionState.ACTIVE) {
                continue;
            }
            if (!isReady(current, rcuId)) {
                SessionRegistry.pilot().interrupt(id, InterruptCause.DESTINATION_UNLOADED, current.getTickCount());
                continue;
            }
            // A split or merge can move the installation to another sublevel; the inputs follow it. The session is
            // also bound here when it became active before the index knew its sublevel (just after assembly), and
            // follows the extended range as the player connects, disconnects or moves.
            syncRoute(current, session, player);
        }
    }

    /**
     * A pilot keeps its installation loaded only while its inputs reach it. Out of reach the session stays open but
     * holds nothing, and once the installation unloads it waits for the link, with no time limit.
     */
    private static void followReach(MinecraftServer current, ServerPlayer player, Session session) {
        UUID id = session.id();
        UUID rcuId = session.intent().rcuId();
        if (!RemoteReach.pilotReaches(current, player, rcuId)) {
            LoadingService.suspend(current, session);
            if (!isReady(current, rcuId)) {
                SessionRegistry.pilot().loseRange(id, current.getTickCount());
            }
        } else if (LoadingService.resume(current, session)
                && session.interruptCause().orElse(null) == InterruptCause.OUT_OF_RANGE) {
            SessionService.reconnect(current, player, id);
        }
    }

    /** Binds the session to its installation while the extended range reaches it, and unbinds it otherwise. */
    private static void syncRoute(MinecraftServer current, Session session, ServerPlayer player) {
        UUID id = session.id();
        UUID rcuId = session.intent().rcuId();
        Optional<RemoteSignalRouter.Target> target = targetOf(current, rcuId);
        String blocker;
        if (target.isEmpty()) {
            blocker = "installation has no sublevel yet";
        } else if (player != null && TransmitterPilot.inUseBoundTo(current, player, rcuId)) {
            // The transmitter has no transmission of Create's own: either it is within sight or the view extends it.
            blocker = RemoteReach.transmitterRouteBlocker(current, player, rcuId);
        } else {
            blocker = RemoteReach.routeBlocker(current, player, rcuId);
        }
        boolean was = RemoteSignalRouter.INSTANCE.isBound(id);
        if (blocker == null) {
            RemoteSignalRouter.INSTANCE.bind(current, id, session.intent().playerId(), target.get());
        } else {
            RemoteSignalRouter.INSTANCE.unbind(current, id);
        }
        if (was != (blocker == null)) {
            LOGGER.info("Pilot {} of RCU {}: extended link {}", id, rcuId,
                    blocker == null ? "on" : "off (" + blocker + ")");
        }
    }

    /** An FPV session of the player changed state: their active pilots follow it now, not next tick. */
    private static void fpvChanged(UUID playerId) {
        MinecraftServer current = server;
        if (current == null) {
            return;
        }
        for (Session session : SessionRegistry.pilot().sessions()) {
            if (session.state() == SessionState.ACTIVE && session.intent().playerId().equals(playerId)) {
                syncRoute(current, session, playerOf(current, session));
            }
        }
    }

    private static ServerPlayer playerOf(MinecraftServer current, Session session) {
        ServerPlayer player = current.getPlayerList().getPlayer(session.intent().playerId());
        return player != null ? player : SessionRegistry.holderOf(session.id()).orElse(null);
    }

    /** Why a pilot session must end, given what the player holds and is allowed to do now. */
    static Optional<CloseReason> endReason(MinecraftServer current, ServerPlayer player, Session session) {
        SessionService.Outcome refusal = SessionService.refusalFor(current, player, session.intent());
        if (refusal != null) {
            return Optional.of(reasonFor(refusal, player));
        }
        if (!ActiveController.inUseBoundTo(player, session.intent().rcuId(), id -> RcuRegistry.resolve(current, id))
                && !TransmitterPilot.inUseBoundTo(current, player, session.intent().rcuId())) {
            return Optional.of(replacementReason(player));
        }
        return Optional.empty();
    }

    private static CloseReason reasonFor(SessionService.Outcome refusal, ServerPlayer player) {
        return switch (refusal) {
            case UNKNOWN_RCU -> CloseReason.RCU_DESTROYED;
            case DENIED -> CloseReason.ACCESS_REVOKED;
            case PROTECTED -> CloseReason.PROTECTED_AREA;
            case NOT_PAIRED -> replacementReason(player);
            default -> CloseReason.EQUIPMENT_REMOVED;
        };
    }

    /** The controller in use is another one, or no controller is in use at all. */
    private static CloseReason replacementReason(ServerPlayer player) {
        return ActiveController.holdsAny(player) ? CloseReason.ITEM_CHANGED : CloseReason.EQUIPMENT_REMOVED;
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
            syncRoute(current, session, playerOf(current, session));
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
                PilotOutput.refresh(level, pos);
            }
        });
    }
}
