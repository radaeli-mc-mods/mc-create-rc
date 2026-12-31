package com.radaeli.create_rc.rcu;

import com.mojang.serialization.MapCodec;
import com.radaeli.create_rc.permissions.RcuAccessService;
import com.radaeli.create_rc.pilot.PilotOutput;
import com.radaeli.create_rc.registry.WrenchRemovable;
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
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The Remote Control Unit. It is passive: it has no ticker and no energy. Its identity is kept by
 * {@link RemoteControlUnitBlockEntity} and by the server index in {@link RcuRegistry}.
 *
 * <p>Sable moves blocks between a static position and a sublevel plot with
 * {@link BlockSubLevelAssemblyListener}. Breaking or exploding the block removes the identity, but a
 * move must not, so the listener brackets each move.
 *
 * <p>{@link #FACING} is where its top points: up on a floor, down from a ceiling, away from a wall. Everything on it is
 * turned with it by {@link RcuMount}.
 */
public final class RemoteControlUnitBlock extends BaseEntityBlock implements BlockSubLevelAssemblyListener, WrenchRemovable {
    public static final MapCodec<RemoteControlUnitBlock> CODEC = simpleCodec(RemoteControlUnitBlock::new);
    /** Up by default, which is how every RCU stood before it could be mounted on walls and ceilings. */
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    /** The tier of the installed antenna, 0 for none. Kept in agreement with the antenna slot by the block entity. */
    public static final IntegerProperty ANTENNA = IntegerProperty.create("antenna", 0, 4);

    /** A GPS module is installed; kept like {@link #ANTENNA}. */
    public static final BooleanProperty GPS = BooleanProperty.create("gps");

    /** By where the top points, then antenna tier; the selection also by GPS, off then on. */
    private final Map<Direction, VoxelShape[]> collision = new EnumMap<>(Direction.class);
    private final Map<Direction, VoxelShape[][]> selection = new EnumMap<>(Direction.class);

    public RemoteControlUnitBlock(BlockBehaviour.Properties properties) {
        super(properties);
        for (Direction facing : Direction.values()) {
            Quaterniond turn = turn(facing);
            VoxelShape[] stops = new VoxelShape[RcuOutline.TIERS + 1];
            VoxelShape[][] aimed = new VoxelShape[RcuOutline.TIERS + 1][2];
            for (int tier = 0; tier <= RcuOutline.TIERS; tier++) {
                stops[tier] = shape(RcuMount.turned(RcuOutline.collision(tier), turn));
                aimed[tier][0] = shape(RcuMount.turned(RcuOutline.selection(tier, false), turn));
                aimed[tier][1] = shape(RcuMount.turned(RcuOutline.selection(tier, true), turn));
            }
            collision.put(facing, stops);
            selection.put(facing, aimed);
        }
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(POWERED, false).setValue(ANTENNA, 0).setValue(GPS, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED, ANTENNA, GPS);
    }

    /** How a standing RCU is turned to have its top towards {@code facing}. */
    public static Quaterniond turn(Direction facing) {
        return RcuMount.turn(facing.getStepX(), facing.getStepY(), facing.getStepZ());
    }

    /** Its back goes on the face clicked: a floor, a wall or a ceiling. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return selection.get(state.getValue(FACING))[state.getValue(ANTENNA)][state.getValue(GPS) ? 1 : 0];
    }

    /** An antenna is outlined but does not stand in anyone's way, nor weigh on a vehicle's shape. */
    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return collision.get(state.getValue(FACING))[state.getValue(ANTENNA)];
    }

    private static VoxelShape shape(List<double[]> boxes) {
        return boxes.stream().map(b -> Block.box(b[0], b[1], b[2], b[3], b[4], b[5])).reduce(Shapes.empty(), Shapes::or);
    }

    /** An upgrade in hand goes into its slot of the RCU; anything else opens the screen. */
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
