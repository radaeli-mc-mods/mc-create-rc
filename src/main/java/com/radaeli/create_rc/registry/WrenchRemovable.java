package com.radaeli.create_rc.registry;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A block Create's wrench takes away with a sneaking click, by Create's own path: the break event first, so that claims
 * are asked, the drops into the player's inventory, and the wrench's sound. Every block of this mod implements it, which
 * a GameTest holds.
 *
 * <p>A plain click with the wrench does nothing of its own: the RCU opens its screen and the camera has Create's value
 * boxes. Create's rotation menu turns both.
 */
public interface WrenchRemovable extends IWrenchable {
    @Override
    default InteractionResult onWrenched(BlockState state, UseOnContext context) {
        return InteractionResult.PASS;
    }
}
