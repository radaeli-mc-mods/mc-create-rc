package com.radaeli.create_rc.loading;

import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.Session;
import com.radaeli.create_rc.session.SessionManager;
import com.radaeli.create_rc.session.SessionRegistry;
import com.radaeli.create_rc.session.SessionState;
import net.minecraft.server.MinecraftServer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * On-demand loading driven by sessions (PRD 8.1–8.8). Every open session of a sublevel installation, pilot or
 * FPV, holds one reference to that sublevel; the sublevel and the chunks around it stay loaded while any
 * reference exists, and for the grace period after the last one ends. Nothing here is persisted: after a
 * restart, loading resumes only when a new session is opened.
 *
 * <ul>
 *     <li>{@link #admit} is asked by {@code SessionService} before a session is opened, and {@link #attach}
 *     right after, so quotas are checked before anything exists.</li>
 *     <li>A session that ends releases its reference in the same tick, through a session listener. Its
 *     inputs were already removed by the pilot listener, so the grace period never keeps a signal alive.</li>
 *     <li>Each tick, sessions waiting in {@code LOADING} become {@code ACTIVE} once their installation is
 *     ready; references follow an installation that changed sublevel; failed loads close their sessions.</li>
 * </ul>
 *
 * <p>A session whose link does not reach its installation gives its reference up ({@link #suspend}) and takes it
 * again when the link returns ({@link #resume}), so a vehicle nobody can reach is not kept loaded.
 *
 * <p>Static installations (no sublevel) are never force-loaded (PRD 8.7): they get no reference at all.
 * Server thread only.
 */
public final class LoadingService {
    /** The answer to a request for loading, before a session exists. */
    public enum Admission {
        /** The installation is static or already ready, and needs no loading. */
        NOT_NEEDED,
        /** A reference will be taken; the installation may still have to load. */
        ADMITTED,
        /** The installation is not loaded, and remote loading is disabled. */
        DISABLED,
        PLAYER_LIMIT,
        GLOBAL_LIMIT
    }

    private static final LoadReferences REFERENCES = new LoadReferences();
    private static final SublevelLoader LOADER = new SublevelLoader();
    /** Open sessions that hold nothing on purpose, because their link does not reach the installation. */
    private static final Set<UUID> SUSPENDED = new HashSet<>();
    private static MinecraftServer server;

    private LoadingService() {
    }

    /** Connects to the session managers. Called once, from the mod constructor. */
    public static void register() {
        SessionManager.Listener release = LoadingService::stateChanged;
        SessionRegistry.pilot().addListener(release);
        SessionRegistry.fpv().addListener(release);
    }

    /**
     * Whether a session of {@code player} on {@code entry} may take a loading reference. A static installation
     * needs none. A sublevel installation always takes one, even when it is loaded already, so that it stays
     * loaded when it moves away from the players.
     */
    public static Admission admit(MinecraftServer current, UUID player, RcuEntry entry, boolean ready) {
        server = current;
        UUID sublevel = entry.sublevelId();
        if (sublevel == null) {
            return Admission.NOT_NEEDED;
        }
        if (!LoadingConfig.remoteLoading()) {
            return ready ? Admission.NOT_NEEDED : Admission.DISABLED;
        }
        return switch (REFERENCES.admission(player, sublevel,
                LoadingConfig.maxSublevelsPerPlayer(), LoadingConfig.maxSublevelsGlobal())) {
            case ACQUIRED, JOINED -> Admission.ADMITTED;
            case PLAYER_LIMIT -> Admission.PLAYER_LIMIT;
            case GLOBAL_LIMIT -> Admission.GLOBAL_LIMIT;
        };
    }

    /** Takes the reference of a session that {@link #admit} admitted. */
    public static void attach(MinecraftServer current, Session session, RcuEntry entry) {
        server = current;
        UUID sublevel = entry.sublevelId();
        if (sublevel == null || !LoadingConfig.remoteLoading()) {
            return;
        }
        LoadReferences.Admission admission = REFERENCES.acquire(session.id(), session.intent().playerId(), sublevel,
                LoadingConfig.maxSublevelsPerPlayer(), LoadingConfig.maxSublevelsGlobal());
        if (admission.admitted()) {
            LOADER.request(current, entry.location().dimension(), sublevel);
        }
    }

    /**
     * The link of {@code session} does not reach its installation: the session gives up its reference, which starts
     * the grace period when it was the last one, and takes none until {@link #resume}.
     */
    public static void suspend(MinecraftServer current, Session session) {
        server = current;
        if (SUSPENDED.add(session.id())) {
            REFERENCES.release(session.id(), current.getTickCount(), LoadingConfig.gracePeriodTicks());
        }
    }

    /**
     * The link of {@code session} reaches its installation again: it takes its reference back.
     *
     * @return whether the session may go on; {@code false} while the installation is not loaded and may not be
     * loaded for it (quota full, or remote loading disabled), which the next call tries again
     */
    public static boolean resume(MinecraftServer current, Session session) {
        server = current;
        if (!SUSPENDED.contains(session.id())) {
            return true;
        }
        Optional<RcuEntry> entry = PermissionService.entry(current, session.intent().rcuId());
        if (entry.isEmpty()) {
            return false;
        }
        boolean ready = RcuRegistry.isReady(current, entry.get());
        if (admit(current, session.intent().playerId(), entry.get(), ready) == Admission.ADMITTED) {
            attach(current, session, entry.get());
        } else if (!ready) {
            return false;
        }
        SUSPENDED.remove(session.id());
        return true;
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        tick(event.getServer());
    }

    static void tick(MinecraftServer current) {
        server = current;
        SessionManager.setLoadTimeoutTicks(LoadingConfig.loadTimeoutTicks());
        long now = current.getTickCount();
        follow(current, now);
        for (UUID expired : REFERENCES.expire(now)) {
            LOADER.release(current, expired);
        }
        LOADER.tick(current);
        failLost(current);
        activateReady(current, now);
    }

    /** Every request and ticket is removed. Sessions were closed by the session registry first. */
    public static void onServerStopping(MinecraftServer current) {
        LOADER.clear(current);
        REFERENCES.clear();
        SUSPENDED.clear();
        server = null;
    }

    /* Diagnostics, for commands and tests. */

    public static LoadReferences references() {
        return REFERENCES;
    }

    public static SublevelLoader loader() {
        return LOADER;
    }

    /** Whether the session's installation is ready to be used now. */
    public static boolean isReady(MinecraftServer current, Session session) {
        return PermissionService.entry(current, session.intent().rcuId())
                .map(entry -> RcuRegistry.isReady(current, entry))
                .orElse(false);
    }

    private static void stateChanged(Session session, SessionState previous) {
        if (session.state() != SessionState.CLOSED) {
            return;
        }
        SUSPENDED.remove(session.id());
        MinecraftServer current = server;
        long now = current == null ? 0 : current.getTickCount();
        REFERENCES.release(session.id(), now, LoadingConfig.gracePeriodTicks());
    }

    /**
     * Keeps every session's reference on the sublevel its installation is on now. A split or a merge moves it to
     * another sublevel, a disassembly leaves it static, and an assembly puts a static one on a sublevel.
     */
    private static void follow(MinecraftServer current, long now) {
        for (Session session : SessionRegistry.all()) {
            if (SUSPENDED.contains(session.id())) {
                continue;
            }
            Optional<RcuEntry> entry = PermissionService.entry(current, session.intent().rcuId());
            if (entry.isEmpty()) {
                continue;
            }
            @Nullable UUID currentSublevel = entry.get().sublevelId();
            Optional<UUID> held = REFERENCES.sublevelOf(session.id());
            if (held.isEmpty()) {
                // A session that had nothing to hold, now on a sublevel: it takes a reference within the quotas,
                // and goes without one while they are full.
                if (currentSublevel != null && LoadingConfig.remoteLoading()
                        && REFERENCES.acquire(session.id(), session.intent().playerId(), currentSublevel,
                        LoadingConfig.maxSublevelsPerPlayer(), LoadingConfig.maxSublevelsGlobal()).admitted()) {
                    LOADER.request(current, entry.get().location().dimension(), currentSublevel);
                }
                continue;
            }
            if (held.get().equals(currentSublevel)) {
                continue;
            }
            if (currentSublevel == null) {
                // Disassembled: a static installation is never force-loaded.
                REFERENCES.release(session.id(), now, LoadingConfig.gracePeriodTicks());
            } else {
                REFERENCES.move(session.id(), currentSublevel, now, LoadingConfig.gracePeriodTicks());
                LOADER.request(current, entry.get().location().dimension(), currentSublevel);
            }
        }
    }

    /** A sublevel that was destroyed, or that could not be found or loaded, ends the sessions waiting on it. */
    private static void failLost(MinecraftServer current) {
        for (UUID sublevel : REFERENCES.sublevels()) {
            if (LOADER.state(sublevel) != SublevelLoader.State.FAILED) {
                continue;
            }
            for (UUID holder : REFERENCES.drop(sublevel)) {
                SessionRegistry.closeWhere(session -> session.id().equals(holder), CloseReason.DESTINATION_LOST);
            }
            LOADER.release(current, sublevel);
        }
    }

    /** Sessions waiting for their installation become active once it is ready. Inputs start only then. */
    private static void activateReady(MinecraftServer current, long now) {
        for (Session session : SessionRegistry.all()) {
            if (session.state() == SessionState.LOADING && isReady(current, session)) {
                SessionRegistry.managerFor(session.intent().kind()).advance(session.id(), SessionState.ACTIVE, now);
            }
        }
    }
}
