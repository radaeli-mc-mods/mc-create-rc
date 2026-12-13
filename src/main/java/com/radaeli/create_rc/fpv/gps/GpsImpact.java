package com.radaeli.create_rc.fpv.gps;

import com.radaeli.create_rc.rcu.UpgradeImpact;
import com.radaeli.create_rc.rcu.UpgradeImpact.Emphasis;

import java.util.List;

/** What the GPS module, or its absence, does to an installation, for the RCU home. Pure. */
public final class GpsImpact {
    private GpsImpact() {
    }

    /** With the module, the first line is the one the upgrades menu has room for. */
    public static List<UpgradeImpact.Line> describe(boolean installed) {
        return installed
                ? List.of(
                UpgradeImpact.Line.of("upgrade.create_rc.gps.navigation", "upgrade.create_rc.gps.fpv", Emphasis.POSITIVE),
                UpgradeImpact.Line.note("upgrade.create_rc.gps.shows", Emphasis.NORMAL))
                : List.of(UpgradeImpact.Line.note("upgrade.create_rc.gps.none", Emphasis.MUTED));
    }
}
