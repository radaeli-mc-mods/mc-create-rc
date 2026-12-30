package com.radaeli.create_rc.fpv.camera;

import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.EnumMap;
import java.util.Map;

/** Create's value box of the camera's field of view, on every face, lying on the part of the camera that face shows. */
final class CameraFovBox extends ValueBoxTransform.Sided {
    /** Create draws the box this far out of its place, so its place is this far inside the surface. */
    private static final double SUNK = 0.5;
    /** By where the lens looks, then by the face of the block, in blocks. */
    private static final Map<Direction, Map<Direction, Vec3>> PLACES = new EnumMap<>(Direction.class);

    static {
        for (Direction facing : Direction.values()) {
            Map<Direction, Vec3> places = new EnumMap<>(Direction.class);
            for (CameraOutline.FovSpot spot : CameraOutline.fovSpots()) {
                Vec3 out = Vec3.atLowerCornerOf(Direction.valueOf(spot.side()).getNormal());
                Vec3 place = new Vec3(spot.x() - 8, spot.y() - 8, spot.z() - 8).subtract(out.scale(SUNK));
                Vec3 side = turn(facing, out);
                places.put(Direction.getNearest(side.x, side.y, side.z),
                        turn(facing, place).add(8, 8, 8).scale(1 / 16.0));
            }
            PLACES.put(facing, places);
        }
    }

    /** From a camera looking north to one looking {@code facing}, about the block's centre, as the blockstate turns it. */
    private static Vec3 turn(Direction facing, Vec3 v) {
        return switch (facing) {
            case NORTH -> v;
            case EAST -> new Vec3(-v.z, v.y, v.x);
            case SOUTH -> new Vec3(-v.x, v.y, -v.z);
            case WEST -> new Vec3(v.z, v.y, -v.x);
            case UP -> new Vec3(v.x, -v.z, v.y);
            case DOWN -> new Vec3(v.x, v.z, -v.y);
        };
    }

    @Override
    public Vec3 getLocalOffset(LevelAccessor level, BlockPos pos, BlockState state) {
        return state.hasProperty(FpvCameraBlock.FACING) ? PLACES.get(state.getValue(FpvCameraBlock.FACING)).get(getSide())
                : super.getLocalOffset(level, pos, state);
    }

    @Override
    protected Vec3 getSouthLocation() {
        return new Vec3(0.5, 0.5, (16 - SUNK) / 16);
    }
}
