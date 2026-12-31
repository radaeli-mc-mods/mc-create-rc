package com.radaeli.create_rc.fpv.camera;

import com.mojang.serialization.MapCodec;
import com.radaeli.create_rc.registry.ModContent;
import com.radaeli.create_rc.registry.WrenchRemovable;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntityTicker;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The FPV camera. {@link #FACING} is the direction away from its base, where the lens looks until its head is turned
 * in the fork. The lens is placed where the player looks, so a player facing north gets a camera looking north, and
 * sneaking turns it around. The identity, field of view, head angle and static link live on {@link FpvCameraBlockEntity}; the server index is {@link CameraRegistry}.
 *
 * <p>{@link #OBSERVING} lights the front tally LED while at least one active FPV session is viewing this camera.
 */
public final class FpvCameraBlock extends BaseEntityBlock implements WrenchRemovable {
    public static final MapCodec<FpvCameraBlock> CODEC = simpleCodec(FpvCameraBlock::new);
    public static final DirectionProperty FACING = net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
    public static final BooleanProperty OBSERVING = BooleanProperty.create("observing");

    /**
     * Where a camera facing up or down looks once its head is turned level. The default is what a camera had before
     * there was a heading; a horizontal camera always has the default.
     */
    public static final DirectionProperty HEADING = DirectionProperty.create("heading", Direction.Plane.HORIZONTAL);

    /** By where the camera is mounted and its head's pitch, made when first asked for. */
    private record Aim(Direction facing, Direction heading, int pitch) {
    }

    private final Map<Aim, VoxelShape> selection = new ConcurrentHashMap<>();
    private final Map<Direction, VoxelShape> collision = new EnumMap<>(Direction.class);

    public FpvCameraBlock(BlockBehaviour.Properties properties) {
        super(properties);
        for (Direction facing : Direction.values()) {
            collision.put(facing, shape(CameraOutline.collision(mount(facing, Direction.SOUTH))));
        }
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HEADING, Direction.SOUTH)
                .setValue(OBSERVING, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HEADING, OBSERVING);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int pitch = level.getBlockEntity(pos) instanceof FpvCameraBlockEntity camera ? camera.pitch() : 0;
        return selection.computeIfAbsent(new Aim(state.getValue(FACING), state.getValue(HEADING), pitch), aim -> {
            Quaterniond mount = mount(aim.facing(), aim.heading());
            return shape(CameraOutline.selection(mount, CameraPose.viewRotation(mount, aim.pitch()), aim.pitch() % 90 == 0));
        });
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return collision.get(state.getValue(FACING));
    }

    private static VoxelShape shape(List<double[]> boxes) {
        VoxelShape shape = Shapes.empty();
        for (double[] box : boxes) {
            shape = Shapes.or(shape, Block.box(box[0], box[1], box[2], box[3], box[4], box[5]));
        }
        return shape;
    }

    /** How the block state turns a camera that looks north. */
    public static Quaterniond mount(Direction facing, Direction heading) {
        return CameraPose.mount(facing.getStepX(), facing.getStepY(), facing.getStepZ(), heading.getStepX(), heading.getStepZ());
    }

    static Quaterniond mount(BlockState state) {
        return mount(state.getValue(FACING), state.getValue(HEADING));
    }

    /** The lens looks where the player does, or, sneaking, back at them: the base goes on the block clicked. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction look = context.getNearestLookingDirection();
        Direction facing = context.isSecondaryUseActive() ? look.getOpposite() : look;
        BlockState state = defaultBlockState().setValue(FACING, facing);
        return facing.getAxis().isVertical() ? state.setValue(HEADING, context.getHorizontalDirection()) : state;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        BlockState turned = state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        return state.getValue(FACING).getAxis().isVertical()
                ? turned.setValue(HEADING, rotation.rotate(state.getValue(HEADING))) : turned;
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.getValue(FACING).getAxis().isVertical()
                ? state.setValue(HEADING, mirror.mirror(state.getValue(HEADING)))
                : state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FpvCameraBlockEntity(pos, state);
    }

    /** Create's behaviours (the field of view box) tick through Create's own ticker, on both sides. */
    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModContent.FPV_CAMERA_ENTITY.get() ? new SmartBlockEntityTicker<>() : null;
    }
}
