package com.radaeli.create_rc.fpv.camera;

import com.mojang.serialization.MapCodec;
import com.radaeli.create_rc.registry.ModContent;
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

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The FPV camera. {@link #FACING} is the direction the lens looks, and the lens is placed where the player
 * looks, so a player facing north gets a camera looking north. The identity, field of view and static link
 * live on {@link FpvCameraBlockEntity}; the server index is {@link CameraRegistry}.
 *
 * <p>{@link #OBSERVING} lights the front tally LED while at least one active FPV session is viewing this camera.
 */
public final class FpvCameraBlock extends BaseEntityBlock {
    public static final MapCodec<FpvCameraBlock> CODEC = simpleCodec(FpvCameraBlock::new);
    public static final DirectionProperty FACING = net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING;
    public static final BooleanProperty OBSERVING = BooleanProperty.create("observing");

    private final Map<Direction, VoxelShape> selection;
    private final Map<Direction, VoxelShape> collision;

    public FpvCameraBlock(BlockBehaviour.Properties properties) {
        this(properties, CameraOutline.ORIGINAL);
    }

    public FpvCameraBlock(BlockBehaviour.Properties properties, CameraOutline outline) {
        super(properties);
        selection = shapes(outline.selection());
        collision = shapes(outline.collision());
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OBSERVING, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OBSERVING);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return selection.get(state.getValue(FACING));
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return collision.get(state.getValue(FACING));
    }

    private static Map<Direction, VoxelShape> shapes(List<int[]> boxes) {
        Map<Direction, VoxelShape> map = new EnumMap<>(Direction.class);
        for (Direction dir : Direction.values()) {
            VoxelShape shape = Shapes.empty();
            for (int[] box : boxes) {
                shape = Shapes.or(shape, rotateBox(dir, box[0], box[1], box[2], box[3], box[4], box[5]));
            }
            map.put(dir, shape);
        }
        return map;
    }

    private static VoxelShape rotateBox(Direction dir, int x1, int y1, int z1, int x2, int y2, int z2) {
        return switch (dir) {
            case NORTH -> Block.box(x1, y1, z1, x2, y2, z2);
            case EAST -> Block.box(16 - z2, y1, x1, 16 - z1, y2, x2);
            case SOUTH -> Block.box(16 - x2, y1, 16 - z2, 16 - x1, y2, 16 - z1);
            case WEST -> Block.box(z1, y1, 16 - x2, z2, y2, 16 - x1);
            case UP -> Block.box(x1, 16 - z2, y1, x2, 16 - z1, y2);
            case DOWN -> Block.box(x1, z1, 16 - y2, x2, z2, 16 - y1);
        };
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getNearestLookingDirection());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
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
