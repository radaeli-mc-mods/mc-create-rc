package com.radaeli.create_rc.fpv.gps;

import net.minecraft.world.item.Item;

/**
 * The GPS module of the Remote Control Unit. It does nothing in the hand: installed in the RCU's GPS slot, it gives
 * the installation's FPV view a compass rose, coordinates and the distance to the player.
 */
public final class GpsModuleItem extends Item {
    public GpsModuleItem(Properties properties) {
        super(properties);
    }
}
