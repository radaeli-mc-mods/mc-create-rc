package com.radaeli.create_rc.control;

import com.simibubi.create.Create;
import com.simibubi.create.content.redstone.link.IRedstoneLinkable;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.createmod.catnip.data.Couple;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Carries the inputs of remote pilots to the Redstone Link receivers of one sublevel, in any dimension.
 *
 * <p>The remote contribution never enters Create's networks: Create computes a network's power around one
 * actor and delivers it to every listener near that actor, so a virtual transmitter would leak to the
 * neighbours. Instead the contribution is merged into the value at the moment Create delivers it to a
 * receiver that belongs to the target sublevel, using the strongest value like Create does. The pilot's
 * own local input and every other network are left as Create computes them.
 *
 * <p>Server thread only. {@link #combine} runs on every delivery, so it returns at once when nothing is bound.
 */
public final class RemoteSignalRouter {
    /** The sublevel a session routes to, and the dimension it lives in. */
    public record Target(ResourceKey<Level> dimension, UUID subLevelId) {
    }

    private record Binding(UUID player, Target target) {
    }

    public static final RemoteSignalRouter INSTANCE = new RemoteSignalRouter();

    private final Map<UUID, Binding> bindings = new HashMap<>();
    private final RemoteInputBook<Couple<Frequency>> inputs = new RemoteInputBook<>();

    private RemoteSignalRouter() {
    }

    /** Routes the inputs of {@code session} to {@code target}. Re-binding moves the session to the new target. */
    public void bind(MinecraftServer server, UUID session, UUID player, Target target) {
        if (bindings.containsKey(session)) {
            retarget(server, session, target);
            return;
        }
        bindings.put(session, new Binding(player, target));
        inputs.open(session);
    }

    /**
     * Moves a bound session to another sublevel, for example after a split. Receivers that are no longer
     * targeted fall back to their native values right away, and the new target receives the inputs.
     */
    public void retarget(MinecraftServer server, UUID session, Target target) {
        Binding previous = bindings.get(session);
        if (previous == null || previous.target().equals(target)) {
            return;
        }
        bindings.put(session, new Binding(previous.player(), target));
        Set<Couple<Frequency>> keys = inputs.keys(session);
        refresh(server, previous.target(), keys);
        refresh(server, target, keys);
    }

    /** Ends the routing of {@code session}: its inputs are removed and the receivers recomputed at once. */
    public void unbind(MinecraftServer server, UUID session) {
        Binding removed = bindings.remove(session);
        Set<Couple<Frequency>> keys = inputs.close(session);
        if (removed != null) {
            refresh(server, removed.target(), keys);
        }
    }

    /** Whether {@code session} is routed right now. */
    public boolean isBound(UUID session) {
        return bindings.containsKey(session);
    }

    /** Records the inputs of a pilot from Create's own packet handling, for each of their bound sessions. */
    public void accept(MinecraftServer server, UUID player, List<Couple<Frequency>> frequencies, boolean pressed) {
        long now = server.getTickCount();
        int strength = pressed ? RemoteInputBook.MAX_STRENGTH : 0;
        for (UUID session : new ArrayList<>(bindings.keySet())) {
            Binding binding = bindings.get(session);
            if (binding == null || !binding.player().equals(player)) {
                continue;
            }
            Set<Couple<Frequency>> changed = new HashSet<>();
            for (Couple<Frequency> frequency : frequencies) {
                if (inputs.accept(session, frequency, strength, now)) {
                    changed.add(frequency);
                }
            }
            refresh(server, binding.target(), changed);
        }
    }

    /** Expires inputs that were not refreshed within {@link RemoteInputBook#TIMEOUT_TICKS}. Once per tick. */
    public void tick(MinecraftServer server) {
        Map<UUID, Set<Couple<Frequency>>> expired = inputs.expire(server.getTickCount());
        expired.forEach((session, keys) -> {
            Binding binding = bindings.get(session);
            if (binding != null) {
                refresh(server, binding.target(), keys);
            }
        });
    }

    /**
     * Called from the mixin on every delivery of a network value to a receiver. Only receivers of a bound
     * target, on a frequency where that session has an input, see a stronger value.
     */
    public int combine(LevelAccessor world, IRedstoneLinkable listener, int nativeStrength) {
        if (bindings.isEmpty() || nativeStrength >= RemoteInputBook.MAX_STRENGTH || !(world instanceof ServerLevel level)) {
            return nativeStrength;
        }
        int strength = nativeStrength;
        Couple<Frequency> frequency = null;
        UUID containing = null;
        boolean resolved = false;
        for (Map.Entry<UUID, Binding> entry : bindings.entrySet()) {
            Target target = entry.getValue().target();
            if (!target.dimension().equals(level.dimension())) {
                continue;
            }
            if (!resolved) {
                frequency = listener.getNetworkKey();
                containing = containingSubLevel(level, listener);
                resolved = true;
            }
            if (!target.subLevelId().equals(containing)) {
                continue;
            }
            strength = Math.max(strength, inputs.strongest(entry.getKey(), frequency));
        }
        return strength;
    }

    /** Number of bound sessions. Diagnostics and tests. */
    public int boundCount() {
        return bindings.size();
    }

    /** Server shutdown: levels are going away, so nothing is refreshed. */
    public void clear() {
        bindings.clear();
        inputs.clear();
    }

    private static UUID containingSubLevel(ServerLevel level, IRedstoneLinkable linkable) {
        SubLevel subLevel = Sable.HELPER.getContaining(level, linkable.getLocation());
        return subLevel == null ? null : subLevel.getUniqueId();
    }

    /** Asks Create to recompute only the target's own receivers on the given frequencies. */
    private static void refresh(MinecraftServer server, Target target, Set<Couple<Frequency>> frequencies) {
        if (frequencies.isEmpty()) {
            return;
        }
        ServerLevel level = server.getLevel(target.dimension());
        if (level == null) {
            return;
        }
        for (Couple<Frequency> frequency : frequencies) {
            // networksIn, not getNetworkOf: the latter creates empty networks as a side effect.
            Set<IRedstoneLinkable> network = Create.REDSTONE_LINK_NETWORK_HANDLER.networksIn(level).get(frequency);
            if (network == null) {
                continue;
            }
            for (IRedstoneLinkable linkable : new ArrayList<>(network)) {
                if (linkable.isListening() && linkable.isAlive()
                        && target.subLevelId().equals(containingSubLevel(level, linkable))) {
                    Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(level, linkable);
                }
            }
        }
    }
}
