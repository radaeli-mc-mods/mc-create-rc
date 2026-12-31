package com.radaeli.create_rc.labels;

import com.radaeli.create_rc.control.ConnectedStructure;
import com.radaeli.create_rc.loading.LoadedBlocks;
import com.radaeli.create_rc.loading.LoadingConfig;
import com.radaeli.create_rc.permissions.PermissionService;
import com.radaeli.create_rc.rcu.RcuEntry;
import com.radaeli.create_rc.rcu.RcuRegistry;
import com.radaeli.create_rc.transmitter.bindings.FrequencyPair;
import com.simibubi.create.Create;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The signals around a player: those of the Redstone Links on the vehicle their transmitter is bound to, wherever it is,
 * and of the links near the player, standing in the world or on any other vehicle, where claims let them use blocks. Reads
 * Create's in-memory networks, so it loads nothing.
 */
public final class SignalSurvey {
    private SignalSurvey() {
    }

    /** @param bound the RCU the transmitter is bound to, or {@code null}; one the player may not use is left out */
    public static List<SignalCatalog.Entry<FrequencyPair>> around(ServerPlayer player, @Nullable UUID bound) {
        List<SignalCatalog.Found<FrequencyPair>> found = new ArrayList<>();
        Set<IRedstoneLinkable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        RcuEntry entry = bound == null ? null : PermissionService.entry(player.server, bound)
                .filter(rcu -> PermissionService.mayUse(rcu, player.getUUID())).orElse(null);
        ServerLevel home = entry == null || entry.sublevelId() == null ? null : RcuRegistry.levelOf(player.server, entry);
        if (home != null) {
            Set<UUID> structure = ConnectedStructure.of(home, entry.sublevelId());
            collect(home, link -> {
                SubLevel holder = Sable.HELPER.getContaining(home, link.getLocation());
                return holder != null && structure.contains(holder.getUniqueId());
            }, true, seen, found);
        }
        ServerLevel here = player.serverLevel();
        double range = LoadingConfig.nearbySignalRange();
        collect(here, link -> {
            SubLevel holder = Sable.HELPER.getContaining(here, link.getLocation());
            Vec3 centre = Vec3.atCenterOf(link.getLocation());
            Vec3 world = holder == null ? centre : holder.logicalPose().transformPosition(centre);
            return world.distanceToSqr(player.position()) <= range * range
                    && PermissionService.allowsExternally(player, here, link.getLocation());
        }, false, seen, found);
        return SignalCatalog.of(found);
    }

    /** The name of the block the Redstone Link at {@code link} is placed on, or empty when there is none to tell. */
    private static String blockUnder(ServerLevel level, BlockPos link) {
        BlockState state = LoadedBlocks.state(level, link);
        if (state == null || !state.hasProperty(BlockStateProperties.FACING)) {
            return "";
        }
        BlockState under = LoadedBlocks.state(level, link.relative(state.getValue(BlockStateProperties.FACING).getOpposite()));
        return under == null || under.isAir() ? "" : under.getBlock().getDescriptionId();
    }

    private static void collect(ServerLevel level, Predicate<IRedstoneLinkable> wanted, boolean aboard,
                                Set<IRedstoneLinkable> seen, List<SignalCatalog.Found<FrequencyPair>> found) {
        for (Set<IRedstoneLinkable> network : Create.REDSTONE_LINK_NETWORK_HANDLER.networksIn(level).values()) {
            for (IRedstoneLinkable link : network) {
                // A controller's own keys are on the networks too, while they are held: they are no link.
                if (!(link instanceof LinkBehaviour) && !link.isListening() || seen.contains(link)) {
                    continue;
                }
                FrequencyPair pair = FrequencyPair.of(link.getNetworkKey());
                if (!pair.isEmpty() && link.isAlive() && wanted.test(link)) {
                    seen.add(link);
                    String label = link instanceof LinkBehaviour behaviour ? LinkLabelBehaviour.labelOf(behaviour.blockEntity) : "";
                    found.add(new SignalCatalog.Found<>(pair, label, label.isEmpty() ? blockUnder(level, link.getLocation()) : "",
                            aboard));
                }
            }
        }
    }
}
