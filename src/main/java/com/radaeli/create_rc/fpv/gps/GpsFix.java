package com.radaeli.create_rc.fpv.gps;

/**
 * Where an installation's RCU is in the world, as the server last told a player.
 *
 * @param sameDimension the player is in the installation's dimension; without it there is no distance or direction
 */
public record GpsFix(double x, double y, double z, boolean sameDimension) {
}
