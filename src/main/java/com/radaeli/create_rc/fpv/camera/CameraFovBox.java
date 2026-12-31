package com.radaeli.create_rc.fpv.camera;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** The value box of the camera's field of view: on the back of its base, and on the front, top and bottom of its head. */
final class CameraFovBox extends CameraBox {
    /** How squarely a face of the head must look at the player to show the box. */
    private static final double SQUARE = 0.6;

    @Override
    Place place(Direction side, Quaterniond mount, int pitch) {
        if (side == Direction.SOUTH) {
            return new Place(CameraOutline.fovBack(), mount);
        }
        Vector3d aimed = new Quaterniond().rotateX(Math.toRadians(-pitch))
                .transform(new Vector3d(side.getStepX(), side.getStepY(), side.getStepZ()));
        Place best = null;
        double squarest = SQUARE;
        for (CameraOutline.Spot spot : CameraOutline.fovHead()) {
            Place place = new Place(spot, CameraPose.viewRotation(mount, pitch));
            double square = place.out().dot(aimed);
            if (square > squarest) {
                squarest = square;
                best = place;
            }
        }
        return best;
    }

    @Override
    protected boolean isSideActive(BlockState state, Direction side) {
        return own(state, side).getAxis() != Direction.Axis.X;
    }
}
