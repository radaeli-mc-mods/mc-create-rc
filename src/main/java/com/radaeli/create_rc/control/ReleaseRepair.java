package com.radaeli.create_rc.control;

import com.simibubi.create.Create;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;

import java.util.ArrayList;
import java.util.Set;

/**
 * Clears the last input a Linked Controller leaves on receivers that moved out of its range while it was held.
 *
 * <p>Create updates a network around one actor and only delivers to receivers within range of it. When a held
 * controller's input ends, Create removes it and updates the receivers near where it was pressed. A receiver
 * that it powered while near and that has left that range since, like one on a sublevel flying away, never
 * hears the release and keeps the signal for good. Here each such receiver is recomputed from its own position,
 * which gives the value its in-range transmitters (and an active remote route) justify. Ranges stay Create's.
 *
 * <p>Server thread only.
 */
public final class ReleaseRepair {
    private ReleaseRepair() {
    }

    /** Called from the mixin right after Create removed a controller input from its network. */
    public static void entryRemoved(LevelAccessor world, IRedstoneLinkable entry) {
        if (!(world instanceof ServerLevel)) {
            return;
        }
        // networksIn, not getNetworkOf: the latter creates empty networks as a side effect.
        Set<IRedstoneLinkable> network = Create.REDSTONE_LINK_NETWORK_HANDLER.networksIn(world).get(entry.getNetworkKey());
        if (network == null) {
            return;
        }
        for (IRedstoneLinkable linkable : new ArrayList<>(network)) {
            if (linkable.isListening() && linkable.isAlive()
                    && !RedstoneLinkNetworkHandler.withinRange(entry, linkable)) {
                Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(world, linkable);
            }
        }
    }
}
