package com.radaeli.create_rc.mixin;

import com.radaeli.create_rc.fpv.island.AreaDiff;
import com.radaeli.create_rc.fpv.island.FpvIslands;
import com.radaeli.create_rc.fpv.island.UnionTrackingView;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheCenterPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.EventHooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/**
 * A player observing an FPV camera with their own level tracks a second area, the camera's island, besides the one
 * around their body (fpv/island). Vanilla builds a single circle for the player every tick and applies it;
 * {@code ChunkTrackingView.difference} cannot diff anything but two circles, so while an island exists, or the
 * player's view still is a union, this applies the view itself: the body's circle plus the island, diffed
 * component by component ({@link AreaDiff}) so that only the chunks that really entered or left are sent or
 * forgotten. Every other case, and the last application when the view is dropped, is vanilla's.
 */
@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
    @Shadow
    @Final
    ServerLevel level;

    @Shadow
    public abstract LevelChunk getChunkToSend(long packed);

    @Inject(method = "applyChunkTrackingView", at = @At("HEAD"), cancellable = true)
    private void createRc$applyWithIsland(ServerPlayer player, ChunkTrackingView next, CallbackInfo ci) {
        if (player.level() != level || !(next instanceof ChunkTrackingView.Positioned body)) {
            return;
        }
        ChunkTrackingView old = player.getChunkTrackingView();
        FpvIslands.Island island = FpvIslands.in(player, level);
        if (island == null && !(old instanceof UnionTrackingView)) {
            return;
        }
        List<AreaDiff.Circle> before = UnionTrackingView.circlesOf(old);
        ChunkTrackingView target = island == null ? body : new UnionTrackingView(body, island.area());
        List<AreaDiff.Circle> after = UnionTrackingView.circlesOf(target);
        if (before == null || after == null || player.connection == null) {
            return;
        }
        ci.cancel();
        if (old.equals(target)) {
            return;
        }
        ChunkPos oldCenter = old instanceof ChunkTrackingView.Positioned positioned ? positioned.center()
                : old instanceof UnionTrackingView union ? union.body().center() : null;
        if (!body.center().equals(oldCenter)) {
            player.connection.send(new ClientboundSetChunkCacheCenterPacket(body.center().x, body.center().z));
        }
        AreaDiff.diff(before, after, packed -> markPending(player, packed), packed -> drop(player, packed));
        player.setChunkTrackingView(target);
    }

    private void markPending(ServerPlayer player, long packed) {
        LevelChunk chunk = getChunkToSend(packed);
        if (chunk != null) {
            player.connection.chunkSender.markChunkPendingToSend(chunk);
            EventHooks.fireChunkWatch(player, chunk, player.serverLevel());
        }
    }

    private static void drop(ServerPlayer player, long packed) {
        ChunkPos pos = new ChunkPos(packed);
        EventHooks.fireChunkUnWatch(player, pos, player.serverLevel());
        player.connection.chunkSender.dropChunk(player, pos);
    }
}
