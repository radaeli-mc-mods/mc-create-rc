package com.radaeli.create_rc.fpv.camera;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaterniond;

/** The value box of the camera's angle, on the pins of the two arms its head turns about. */
final class CameraAngleBox extends CameraBox {
    @Override
    Place place(Direction side, Quaterniond mount, int pitch) {
        return CameraOutline.angleSpots().stream().filter(spot -> spot.side().equals(side.name())).findFirst()
                .map(spot -> new Place(spot, mount)).orElse(null);
    }

    @Override
    protected boolean isSideActive(BlockState state, Direction side) {
        return own(state, side).getAxis() == Direction.Axis.X;
    }
}
