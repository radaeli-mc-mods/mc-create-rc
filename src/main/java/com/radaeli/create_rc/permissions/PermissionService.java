package com.radaeli.create_rc.permissions;

import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.SessionRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Server-side authorisation. It resolves the RCU's current settings from the index, applies
 * {@link RcuAccess}, and closes sessions that a change has made unauthorised.
 *
 * <p>Authorisation is evaluated for the player who makes the request, at the moment of the request.
 * The owner's presence does not matter (D01).
 */
public final class PermissionService {

    /**
     * Policy from outside this mod, such as a claim system. The default is vanilla protection: spawn
     * protection and the server's own build rules, through {@link net.minecraft.world.level.Level#mayInteract}.
     */
    @FunctionalInterface
    public interface ExternalAuthorizer {
        boolean allows(ServerPlayer player, ServerLevel level, BlockPos pos);
    }

    private static ExternalAuthorizer externalAuthorizer = (player, level, pos) -> level.mayInteract(player, pos);

    private PermissionService() {
    }

    /** Replaces the external policy. Intended for optional integrations; they must register it only when present. */
    public static void setExternalAuthorizer(ExternalAuthorizer authorizer) {
        externalAuthorizer = Objects.requireNonNull(authorizer, "authorizer");
    }

    public static boolean allowsExternally(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return externalAuthorizer.allows(player, level, pos);
    }

    /** Whether {@code player} may use the RCU, judged against its current index entry. */
    public static boolean mayUse(MinecraftServer server, UUID rcuId, UUID player) {
        return RcuRegistry.indexOf(server).find(rcuId)
                .map(entry -> mayUse(entry, player))
                .orElse(false);
    }

    public static boolean mayUse(RcuEntry entry, UUID player) {
        return RcuAccess.mayUse(entry.accessMode(), entry.owner(), entry.allowedPlayers(), player);
    }

    /** The entry for {@code rcuId}, if it is still indexed. */
    public static Optional<RcuEntry> entry(MinecraftServer server, UUID rcuId) {
        return RcuRegistry.indexOf(server).find(rcuId);
    }

    /**
     * Closes every session on {@code rcuId} whose player is no longer authorised. Called after any change
     * to the access settings, so that revocation takes effect at once and not at the next request.
     *
     * @return the number of sessions closed
     */
    public static int reevaluate(MinecraftServer server, UUID rcuId) {
        if (entry(server, rcuId).isEmpty()) {
            // A missing entry means the installation was destroyed, which the registry reports itself.
            return 0;
        }
        return SessionRegistry.closeWhere(
                session -> session.intent().rcuId().equals(rcuId)
                        && !mayUse(server, rcuId, session.intent().playerId()),
                CloseReason.ACCESS_REVOKED);
    }
}
