package com.radaeli.create_rc.control;

import com.simibubi.create.Create;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Puts back into its network a Redstone Link that Create dropped while it only looked dead for a moment.
 *
 * <p>Create's {@code updateNetworkOf} removes, for good, every link whose {@code isAlive()} is false at that
 * instant. While Sable assembles a sublevel, a link that was just placed in the plot can fail that check for a
 * tick (its chunk or block entity is not in place yet) when another link on the same frequency updates the
 * network. The link then never hears its frequency again, for Create's own transmitters as well as for remote
 * pilots. Links found dead are remembered here and checked again over the next ticks: one that is alive is
 * added back, one that stays dead is forgotten.
 *
 * <p>Server thread only.
 */
public final class LinkRevival {
    /** How many ticks a dropped link is given to come back. */
    static final int GRACE_TICKS = 20;

    private record Suspect(LevelAccessor world, int ticksLeft) {
    }

    private static final Map<LinkBehaviour, Suspect> SUSPECTS = new IdentityHashMap<>();

    private LinkRevival() {
    }

    /** Called from the mixin when Create judged {@code link} dead during a network update. */
    public static void droppedAsDead(LevelAccessor world, IRedstoneLinkable link) {
        if (world instanceof ServerLevel && link instanceof LinkBehaviour behaviour) {
            SUSPECTS.putIfAbsent(behaviour, new Suspect(world, GRACE_TICKS));
        }
    }

    /** Once per server tick. */
    public static void tick() {
        if (SUSPECTS.isEmpty()) {
            return;
        }
        List<Map.Entry<LinkBehaviour, Suspect>> batch = new ArrayList<>(SUSPECTS.entrySet());
        for (Map.Entry<LinkBehaviour, Suspect> entry : batch) {
            LinkBehaviour link = entry.getKey();
            Suspect suspect = entry.getValue();
            if (link.isAlive()) {
                SUSPECTS.remove(link);
                Set<IRedstoneLinkable> network = Create.REDSTONE_LINK_NETWORK_HANDLER
                        .networksIn(suspect.world()).getOrDefault(link.getNetworkKey(), Collections.emptySet());
                if (!network.contains(link)) {
                    Create.REDSTONE_LINK_NETWORK_HANDLER.addToNetwork(suspect.world(), link);
                }
            } else if (suspect.ticksLeft() <= 1) {
                SUSPECTS.remove(link);
            } else {
                SUSPECTS.put(link, new Suspect(suspect.world(), suspect.ticksLeft() - 1));
            }
        }
    }

    /** Number of links waiting to be checked again. Diagnostics and tests. */
    public static int pending() {
        return SUSPECTS.size();
    }

    public static void clear() {
        SUSPECTS.clear();
    }
}
