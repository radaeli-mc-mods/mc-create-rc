package com.radaeli.create_rc.control;

import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.server.level.ServerLevel;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The sublevels that make up one structure: the one an installation sits on and every other one joined to it,
 * directly or through others. A wing on a swivel bearing is a sublevel of its own, and so is whatever a spring, a
 * rope or a docking connector holds.
 *
 * <p>What counts as joined is Sable's own connection chain, which each connecting block declares; sublevels that are
 * only near each other are not joined. Server thread only.
 */
public final class ConnectedStructure {
    private ConnectedStructure() {
    }

    /** The ids of the structure {@code subLevelId} belongs to, itself always included, even when it is not loaded. */
    public static Set<UUID> of(ServerLevel level, UUID subLevelId) {
        Set<UUID> members = new HashSet<>();
        members.add(subLevelId);
        SubLevelContainer container = SubLevelContainer.getContainer(level);
        SubLevel subLevel = container == null ? null : container.getSubLevel(subLevelId);
        if (subLevel != null && !subLevel.isRemoved()) {
            for (SubLevel connected : SubLevelHelper.getConnectedChain(subLevel)) {
                members.add(connected.getUniqueId());
            }
        }
        return members;
    }
}
