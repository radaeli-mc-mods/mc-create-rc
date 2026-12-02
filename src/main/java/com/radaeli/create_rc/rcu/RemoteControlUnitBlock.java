package com.radaeli.create_rc.rcu;

import com.mojang.serialization.MapCodec;
import com.radaeli.create_rc.pilot.PilotOutput;
import dev.ryanhcode.sable.api.block.BlockSubLevelAssemblyListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * The Remote Control Unit. It is passive: it has no ticker and no energy. Its identity is kept by
 * {@link RemoteControlUnitBlockEntity} and by the server index in {@link RcuRegistry}.
 *
 * <p>Sable moves blocks between a static position and a sublevel plot with
 * {@link BlockSubLevelAssemblyListener}. Breaking or exploding the block removes the identity, but a
 * move must not, so the listener brackets each move.
 */
public final class RemoteControlUnitBlock extends BaseEntityBlock implements BlockSubLevelAssemblyListener {
    public static final MapCodec<RemoteControlUnitBlock> CODEC = simpleCodec(RemoteControlUnitBlock::new);

    public RemoteControlUnitBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** The output of PRD 4.6: full power while a pilot is active, which the block reports on every side. */
    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return PilotOutput.strength(level, pos);
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return PilotOutput.strength(level, pos);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RemoteControlUnitBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer,
                            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit && placer instanceof Player player) {
            unit.setOwner(player.getUUID());
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            RcuRegistry.onRemoved(serverLevel, pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    public void beforeMove(ServerLevel from, ServerLevel to, BlockState state, BlockPos fromPos, BlockPos toPos) {
        RcuRegistry.beginMove(from, fromPos);
    }

    @Override
    public void afterMove(ServerLevel from, ServerLevel to, BlockState state, BlockPos fromPos, BlockPos toPos) {
        RcuRegistry.endMove(from, fromPos, to, toPos);
    }
}
