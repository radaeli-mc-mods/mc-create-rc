package com.radaeli.create_rc.fpv.camera;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

/**
 * A value box of Create's that lies on the part of the camera the aimed face shows ({@link CameraOutline.Spot}), however
 * the camera is mounted. What sits on the head turns with it.
 */
abstract class CameraBox extends ValueBoxTransform.Sided {
    /** Create draws the box this far out of its place, so its place is this far inside the surface. */
    private static final double SUNK = 0.5;
    /** Less than this and the box lies flat, where either way is up. */
    private static final float UPSIDE_DOWN = 0.01F;

    /**
     * A spot on this camera.
     *
     * @param turn how the part that carries it is turned from a camera looking north
     */
    record Place(CameraOutline.Spot spot, Quaterniond turn) {
        Vector3d out() {
            Direction side = Direction.valueOf(spot.side());
            return new Vector3d(side.getStepX(), side.getStepY(), side.getStepZ());
        }

        Vec3 offset() {
            Vector3d at = turn.transform(out().mul(-SUNK).add(spot.x() - 8, spot.y() - 8, spot.z() - 8));
            return new Vec3(at.x / 16 + 0.5, at.y / 16 + 0.5, at.z / 16 + 0.5);
        }
    }

    /**
     * The spot the aimed face shows, or {@code null} when it shows none.
     *
     * @param side  the face as a camera looking north has it
     * @param mount the camera's mount
     * @param pitch the head's pitch, in degrees
     */
    @Nullable
    abstract Place place(Direction side, Quaterniond mount, int pitch);

    /** {@code side} of the block as a camera looking north has it. */
    static Direction own(BlockState state, Direction side) {
        Vector3d own = FpvCameraBlock.mount(state).conjugate()
                .transform(new Vector3d(side.getStepX(), side.getStepY(), side.getStepZ()));
        return Direction.getNearest(own.x, own.y, own.z);
    }

    @Nullable
    private Place place(LevelAccessor level, BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof FpvCameraBlock)) {
            return null;
        }
        int pitch = level.getBlockEntity(pos) instanceof FpvCameraBlockEntity camera ? camera.pitch() : 0;
        return place(own(state, getSide()), FpvCameraBlock.mount(state), pitch);
    }

    @Override
    public Vec3 getLocalOffset(LevelAccessor level, BlockPos pos, BlockState state) {
        Place place = place(level, pos, state);
        return place == null ? null : place.offset();
    }

    /** Lays the box flat on its surface: as on the straight face the surface comes from, then turned with its part. */
    @Override
    public void rotate(LevelAccessor level, BlockPos pos, BlockState state, PoseStack poseStack) {
        Place place = place(level, pos, state);
        if (place == null) {
            super.rotate(level, pos, state, poseStack);
            return;
        }
        Quaterniond mount = FpvCameraBlock.mount(state);
        Vector3d straight = mount.transform(place.out());
        Quaterniond leaning = new Quaterniond(place.turn()).mul(new Quaterniond(mount).conjugate());
        PoseStack laid = new PoseStack();
        laid.mulPose(new Quaternionf(leaning));
        Direction aimed = direction;
        direction = Direction.getNearest(straight.x, straight.y, straight.z);
        super.rotate(level, pos, state, laid);
        direction = aimed;
        // A head that turned over would have its number upside down.
        if (laid.last().normal().transform(new Vector3f(0, 1, 0)).y < -UPSIDE_DOWN) {
            laid.mulPose(Axis.ZP.rotationDegrees(180));
        }
        poseStack.mulPose(laid.last().pose());
    }

    /** Along the aimed face only: the outline around a leaning head stands off its surface. */
    @Override
    public boolean testHit(LevelAccessor level, BlockPos pos, BlockState state, Vec3 localHit) {
        Vec3 offset = isSideActive(state, getSide()) ? getLocalOffset(level, pos, state) : null;
        if (offset == null) {
            return false;
        }
        Vec3 away = localHit.subtract(offset);
        Vec3 out = Vec3.atLowerCornerOf(getSide().getNormal());
        return away.subtract(out.scale(away.dot(out))).length() < scale / 2;
    }

    @Override
    protected Vec3 getSouthLocation() {
        return new Vec3(0.5, 0.5, (16 - SUNK) / 16);
    }
}
