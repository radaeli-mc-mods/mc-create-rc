package com.radaeli.create_rc.session;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The live sessions of the server and the game events that end them. Sessions are never persisted, so
 * a restart leaves nothing behind; the persistent binding remains on the item and in the RCU index.
 *
 * <p>Server thread only.
 */
public final class SessionRegistry {
    /** Provisional cap per player and kind (D08). Not measured. */
    public static final int MAX_SESSIONS_PER_PLAYER = 4;
    /** Provisional cap for the whole server (D08). Not measured. */
    public static final int MAX_SESSIONS_GLOBAL = 32;

    private static final PilotSessionManager PILOT = new PilotSessionManager();
    private static final FpvSessionManager FPV = new FpvSessionManager();

    /**
     * The player object that last opened or reconnected each session. Only a fallback for checks made
     * when the player is not in the server's list; closed sessions are removed from it.
     */
    private static final Map<UUID, ServerPlayer> HOLDERS = new HashMap<>();

    static {
        SessionManager.Listener forgetClosed = (session, previous) -> {
            if (session.state() == SessionState.CLOSED) {
                HOLDERS.remove(session.id());
            }
        };
        PILOT.addListener(forgetClosed);
        FPV.addListener(forgetClosed);
    }

    private SessionRegistry() {
    }

    /** Records the player behind a session, for checks made outside a request from that player. */
    public static void remember(UUID session, ServerPlayer player) {
        HOLDERS.put(session, player);
    }

    public static Optional<ServerPlayer> holderOf(UUID session) {
        return Optional.ofNullable(HOLDERS.get(session));
    }

    public static PilotSessionManager pilot() {
        return PILOT;
    }

    public static FpvSessionManager fpv() {
        return FPV;
    }

    public static SessionManager managerFor(SessionKind kind) {
        return kind == SessionKind.PILOT ? PILOT : FPV;
    }

    /** Whether a new session of {@code kind} would exceed the per-player or the global cap. */
    public static boolean limitReached(SessionKind kind, UUID playerId) {
        return managerFor(kind).countFor(playerId) >= MAX_SESSIONS_PER_PLAYER
                || PILOT.size() + FPV.size() >= MAX_SESSIONS_GLOBAL;
    }

    public static List<Session> all() {
        List<Session> all = new ArrayList<>(PILOT.sessions());
        all.addAll(FPV.sessions());
        return List.copyOf(all);
    }

    public static int closeWhere(Predicate<Session> predicate, CloseReason reason) {
        return PILOT.closeWhere(predicate, reason) + FPV.closeWhere(predicate, reason);
    }

    public static int closeAllFor(UUID playerId, CloseReason reason) {
        return closeWhere(session -> session.intent().playerId().equals(playerId), reason);
    }

    public static int closeAllForRcu(UUID rcuId, CloseReason reason) {
        return closeWhere(session -> session.intent().rcuId().equals(rcuId), reason);
    }

    /** Sessions of a merged RCU carry on with the one that took its place. */
    public static int retarget(UUID from, UUID to) {
        return PILOT.retarget(from, to) + FPV.retarget(from, to);
    }

    public static void tick(long now) {
        PILOT.tick(now);
        FPV.tick(now);
    }

    public static void clear() {
        closeWhere(session -> true, CloseReason.SERVER_STOPPING);
    }

    /* Game events. Each one ends the sessions it affects in the same tick it is observed. */

    public static void onServerTickPost(ServerTickEvent.Post event) {
        tick(event.getServer().getTickCount());
    }

    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        closeAllFor(event.getEntity().getUUID(), CloseReason.LOGOUT);
    }

    public static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            closeAllFor(player.getUUID(), CloseReason.DEATH);
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        clear();
    }
}
