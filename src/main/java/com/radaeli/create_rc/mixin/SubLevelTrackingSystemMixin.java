package com.radaeli.create_rc.mixin;

import com.radaeli.create_rc.fpv.island.FpvIslands;
import dev.ryanhcode.sable.SableConfig;
import dev.ryanhcode.sable.sublevel.system.SubLevelTrackingSystem;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Sable tracks a sublevel to a player only while it is within its tracking range of their body. A player observing a
 * camera through an island must also get the sublevels around that camera, above all the vehicle the camera is on,
 * however far it is from the body.
 */
@Mixin(SubLevelTrackingSystem.class)
abstract class SubLevelTrackingSystemMixin {
    @Shadow
    @Final
    private ServerLevel level;

    @Inject(method = "shouldLoad", at = @At("HEAD"), cancellable = true)
    private void createRc$trackNearIslands(Player player, Vector3dc position, CallbackInfoReturnable<Boolean> cir) {
        if (!FpvIslands.isEmpty() && FpvIslands.tracksSublevel(level, player, position.x(), position.y(), position.z(),
                SableConfig.SUB_LEVEL_TRACKING_RANGE.getAsDouble())) {
            cir.setReturnValue(true);
        }
    }
}
