package com.radaeli.create_rc.fpv.gps;

import org.jetbrains.annotations.Nullable;

/**
 * The GPS part of an FPV status.
 *
 * @param installed the RCU has a GPS module
 * @param fix       the RCU's position, or {@code null} while the view has no signal to carry it
 */
public record GpsReport(boolean installed, @Nullable GpsFix fix) {
    /** An RCU without the module. */
    public static final GpsReport NONE = new GpsReport(false, null);
    /** The module is there, but the view carries no position now. */
    public static final GpsReport NO_FIX = new GpsReport(true, null);

    public GpsReport {
        if (!installed && fix != null) {
            throw new IllegalArgumentException("a position without a GPS module");
        }
    }
}
