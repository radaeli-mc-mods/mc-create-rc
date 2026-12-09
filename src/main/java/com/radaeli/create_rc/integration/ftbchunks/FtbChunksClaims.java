package com.radaeli.create_rc.integration.ftbchunks;

import com.radaeli.create_rc.permissions.PermissionService;
import dev.ftb.mods.ftbchunks.FTBChunksWorldConfig;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.ClaimedChunkManager;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FTB Chunks claims as a territorial policy (PRD 16.3). Using an installation counts as interacting with a block
 * where it is: the claim's team decides through its block interaction setting, which already covers members,
 * allies and public access. An unclaimed chunk allows it, and so do FTB's admin protection bypass and its
 * server-wide {@code disable_protection} setting.
 *
 * <p>Only the API is used, and nothing in the world is read: FTB's own interaction check reads the block in the
 * player's dimension and notifies the player, which a check repeated every tick on an installation elsewhere must
 * not do. Load only when FTB Chunks is installed.
 */
public final class FtbChunksClaims implements PermissionService.ClaimPolicy {
    private static final Logger LOGGER = LoggerFactory.getLogger("create_rc");

    private FtbChunksClaims() {
    }

    public static void register() {
        PermissionService.addClaimPolicy(new FtbChunksClaims());
        LOGGER.info("FTB Chunks claims apply to remote control and FPV");
    }

    @Override
    public boolean allows(ServerPlayer player, ResourceKey<Level> dimension, ChunkPos chunk) {
        FTBChunksAPI.API api = FTBChunksAPI.api();
        if (api == null || !api.isManagerLoaded()) {
            return true;
        }
        ClaimedChunkManager manager = api.getManager();
        ClaimedChunk claimed = manager.getChunk(new ChunkDimPos(dimension, chunk));
        if (claimed == null || manager.getBypassProtection(player.getUUID()) || protectionDisabled()) {
            return true;
        }
        return claimed.getTeamData().canPlayerUse(player, FTBChunksProperties.BLOCK_INTERACT_MODE);
    }

    /**
     * The world config is not part of FTB's API. If a later version moves it, claims keep protecting, which is
     * the stricter reading, and the problem is logged once.
     */
    private static boolean protectionDisabled() {
        try {
            return FTBChunksWorldConfig.DISABLE_PROTECTION.get();
        } catch (LinkageError error) {
            if (!warned) {
                warned = true;
                LOGGER.warn("FTB Chunks' disable_protection setting could not be read; claims stay enforced", error);
            }
            return false;
        }
    }

    private static boolean warned;
}
