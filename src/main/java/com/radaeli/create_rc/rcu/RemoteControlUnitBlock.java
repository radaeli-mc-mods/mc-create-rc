package com.radaeli.create_rc.rcu;

import com.mojang.serialization.MapCodec;
import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.pilot.PilotOutput;
import dev.ryanhcode.sable.api.block.BlockSubLevelAssemblyListener;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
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
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    /** The tier of the installed antenna, 0 for none. Kept in agreement with the antenna slot by the block entity. */
    public static final IntegerProperty ANTENNA = IntegerProperty.create("antenna", 0, 4);

    /** A GPS module is installed; kept like {@link #ANTENNA}. */
    public static final BooleanProperty GPS = BooleanProperty.create("gps");

    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0, 0, 0, 16, 4, 16),
            Block.box(1, 4, 1, 15, 7, 15),
            Block.box(0, 7, 0, 16, 12, 16),
            Block.box(6, 12, 6, 10, 14, 10),
            Block.box(2, 12, 7, 4, 16, 9),
            Block.box(12, 12, 7, 14, 16, 9)
    );

    /** The remodel under review (docs/polimento/remote_control_unit.md): cabinet, coil and lid. */
    public static final VoxelShape PREVIEW_SHAPE = Shapes.or(
            Block.box(0, 0, 0, 16, 7, 16),
            Block.box(1, 7, 1, 15, 10, 15),
            Block.box(0, 10, 0, 16, 12, 16),
            Block.box(6, 12, 6, 10, 14, 10),
            Block.box(2, 12, 7, 4, 16, 9),
            Block.box(12, 12, 7, 14, 16, 9)
    );

    private final VoxelShape shape;

    public RemoteControlUnitBlock(BlockBehaviour.Properties properties) {
        this(properties, SHAPE);
    }

    public RemoteControlUnitBlock(BlockBehaviour.Properties properties, VoxelShape shape) {
        super(properties);
        this.shape = shape;
        registerDefaultState(stateDefinition.any().setValue(POWERED, false).setValue(ANTENNA, 0).setValue(GPS, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(POWERED, ANTENNA, GPS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    /** An upgrade in hand goes into its slot of the RCU; anything else opens the access screen as before. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (UpgradeType.of(stack).isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit) {
            RcuUpgradeService.install(serverPlayer, serverLevel, pos, unit, hand);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hitResult) {
        if (player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            RcuAccessService.openScreen(serverPlayer, serverLevel, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /**
     * The output of PRD 4.6: full power while a pilot is active and the owner turned the output on, which the block
     * reports on every side.
     */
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
            // A block Sable moves (or a piston pushes) takes its upgrades along; only a block that goes drops them.
            if (!isMoving && !RcuRegistry.isMoving(serverLevel, pos)
                    && level.getBlockEntity(pos) instanceof RemoteControlUnitBlockEntity unit) {
                unit.dropUpgrades(level, pos);
            }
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
