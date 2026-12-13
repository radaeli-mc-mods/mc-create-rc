package com.radaeli.create_rc.fpv.gps;

import org.jetbrains.annotations.Nullable;

/**
 * What the client keeps of the GPS during one FPV session: the last position received and the camera's last heading,
 * both frozen while there is no signal, so the player can still find where the installation was. Pure.
 */
public final class GpsTrack {
    /**
     * @param fix     the last position received, or {@code null} before the first one
     * @param current that position is from the last status; otherwise it is frozen
     * @param heading the compass heading of the camera when it was last known, in degrees clockwise from north
     */
    public record View(@Nullable GpsFix fix, boolean current, double heading) {
    }

    private boolean installed;
    @Nullable
    private GpsFix fix;
    private boolean current;
    private double heading;

    /** Takes one status. A report without the module forgets everything. */
    public void update(GpsReport report) {
        if (!report.installed()) {
            reset();
            return;
        }
        installed = true;
        current = report.fix() != null;
        if (current) {
            fix = report.fix();
        }
    }

    public void heading(double degrees) {
        heading = GpsReadout.wrap(degrees);
    }

    public void reset() {
        installed = false;
        fix = null;
        current = false;
        heading = 0;
    }

    /** What to show, or {@code null} without the module. */
    @Nullable
    public View view() {
        return installed ? new View(fix, current, heading) : null;
    }
}
