package com.radaeli.create_rc.permissions;

import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.session.CloseReason;
import com.radaeli.create_rc.session.SessionRegistry;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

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

    /**
     * A territorial policy, such as a claim system. It is asked about the chunk where a block really is in the
     * world: for a block on a sublevel, where the sublevel's pose puts it, not its plot position. Unlike
     * {@link ExternalAuthorizer} it must not touch the world, since the installation may be in another dimension
     * than the player, or not loaded at all.
     */
    @FunctionalInterface
    public interface ClaimPolicy {
        boolean allows(ServerPlayer player, ResourceKey<Level> dimension, ChunkPos chunk);
    }

    private static ExternalAuthorizer externalAuthorizer = (player, level, pos) -> level.mayInteract(player, pos);
    private static final List<ClaimPolicy> CLAIM_POLICIES = new CopyOnWriteArrayList<>();

    private PermissionService() {
    }

    /** Replaces the external policy. Intended for optional integrations; they must register it only when present. */
    public static void setExternalAuthorizer(ExternalAuthorizer authorizer) {
        externalAuthorizer = Objects.requireNonNull(authorizer, "authorizer");
    }

    /** Adds a territorial policy. Intended for optional integrations; they must register it only when present. */
    public static void addClaimPolicy(ClaimPolicy policy) {
        CLAIM_POLICIES.add(Objects.requireNonNull(policy, "policy"));
    }

    /**
     * Whether outside policy lets {@code player} use the block at {@code pos}, which is loaded: the server's rules
     * and every territorial policy, at the block's place in the world. For direct interactions such as pairing.
     */
    public static boolean allowsExternally(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return serverRulesAllow(player, level, pos)
                && claimsAllow(player, level.dimension(), worldChunkAt(level, pos));
    }

    /** The server's own rules only (spawn protection, build rules), at the block itself. */
    public static boolean serverRulesAllow(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return externalAuthorizer.allows(player, level, pos);
    }

    /**
     * Whether the territorial policies let {@code player} use the installation where it is now. Asked at every
     * session check, so a vehicle that flies into a claim, a claim made under it, or a change of team or ally
     * takes effect at once. An unloaded installation is judged at the last chunk recorded for its sublevel, so
     * reconnecting cannot load a vehicle inside a claim that would refuse it. When nothing tells where it is, there
     * is nothing to refuse and nothing will be loaded.
     */
    public static boolean claimsAllow(MinecraftServer server, ServerPlayer player, RcuEntry entry) {
        if (CLAIM_POLICIES.isEmpty()) {
            return true;
        }
        ServerLevel level = RcuRegistry.levelOf(server, entry);
        if (level == null) {
            return true;
        }
        ChunkPos chunk = worldChunkOf(server, level, entry);
        return chunk == null || claimsAllow(player, level.dimension(), chunk);
    }

    private static boolean claimsAllow(ServerPlayer player, ResourceKey<Level> dimension, ChunkPos chunk) {
        for (ClaimPolicy policy : CLAIM_POLICIES) {
            if (!policy.allows(player, dimension, chunk)) {
                return false;
            }
        }
        return true;
    }

    /** The world chunk of a loaded block: through the pose of the sublevel that holds it, if any. */
    private static ChunkPos worldChunkAt(ServerLevel level, BlockPos pos) {
        if (CLAIM_POLICIES.isEmpty()) {
            return new ChunkPos(pos);
        }
        SubLevel subLevel = Sable.HELPER.getContaining(level, pos);
        return subLevel == null ? new ChunkPos(pos) : chunkThroughPose(subLevel, pos);
    }

    @Nullable
    private static ChunkPos worldChunkOf(MinecraftServer server, ServerLevel level, RcuEntry entry) {
        BlockPos pos = RcuRegistry.blockPosOf(entry);
        if (entry.sublevelId() == null) {
            return new ChunkPos(pos);
        }
        SubLevel subLevel = SubLevelContainer.getContainer(level).getSubLevel(entry.sublevelId());
        if (subLevel != null) {
            return chunkThroughPose(subLevel, pos);
        }
        String dimension = level.dimension().location().toString();
        return RcuRegistry.lastChunk(server, entry.sublevelId())
                .filter(chunk -> chunk.dimension().equals(dimension))
                .map(chunk -> new ChunkPos(chunk.x(), chunk.z()))
                .orElse(null);
    }

    private static ChunkPos chunkThroughPose(SubLevel subLevel, BlockPos pos) {
        Vec3 world = subLevel.logicalPose().transformPosition(Vec3.atCenterOf(pos));
        return new ChunkPos(BlockPos.containing(world));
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
