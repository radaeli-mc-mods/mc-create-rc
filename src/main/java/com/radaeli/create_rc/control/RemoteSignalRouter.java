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
import java.util.function.IntUnaryOperator;

/**
 * Carries the inputs of remote pilots to the Redstone Link receivers of one structure, in any dimension: the
 * sublevel the installation sits on and every sublevel joined to it ({@link ConnectedStructure}).
 *
 * <p>The remote contribution never enters Create's networks: Create computes a network's power around one
 * actor and delivers it to every listener near that actor, so a virtual transmitter would leak to the
 * neighbours. Instead the contribution is merged into the value at the moment Create delivers it to a
 * receiver that belongs to the target structure, using the strongest value like Create does. The pilot's
 * own local input and every other network are left as Create computes them.
 *
 * <p>Inputs arrive on a {@link Channel}: on/off buttons (Linked Controller, Tweaked buttons) and analog axes
 * (Tweaked axes, 0..15). A button and an axis on the same frequency are kept apart, so releasing one never
 * clears the other, and the receiver sees the strongest of them, as Create would with two transmitters.
 *
 * <p>Server thread only. {@link #combine} runs on every delivery, so it returns at once when nothing is bound.
 */
public final class RemoteSignalRouter {
    /** The sublevel a session routes to, and the dimension it lives in. */
    public record Target(ResourceKey<Level> dimension, UUID subLevelId) {
    }

    /** {@code members} are the sublevels of the target's structure, brought up to date once per tick. */
    private record Binding(UUID player, Target target, Set<UUID> members) {
    }

    /** Where an input comes from. Each controller kind sends its buttons and axes in separate packets. */
    public enum Channel { BUTTON, AXIS }

    private record Key(Channel channel, Couple<Frequency> frequency) {
    }

    private static final Channel[] CHANNELS = Channel.values();

    public static final RemoteSignalRouter INSTANCE = new RemoteSignalRouter();

    private final Map<UUID, Binding> bindings = new HashMap<>();
    private final RemoteInputBook<Key> inputs = new RemoteInputBook<>();

    private RemoteSignalRouter() {
    }

    /** Routes the inputs of {@code session} to {@code target}. Re-binding moves the session to the new target. */
    public void bind(MinecraftServer server, UUID session, UUID player, Target target) {
        if (bindings.containsKey(session)) {
            retarget(server, session, target);
            return;
        }
        bindings.put(session, new Binding(player, target, membersOf(server, target)));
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
        Binding next = new Binding(previous.player(), target, membersOf(server, target));
        bindings.put(session, next);
        Set<Couple<Frequency>> keys = frequencies(inputs.keys(session));
        refresh(server, previous.target(), previous.members(), keys);
        refresh(server, target, next.members(), keys);
    }

    /** Ends the routing of {@code session}: its inputs are removed and the receivers recomputed at once. */
    public void unbind(MinecraftServer server, UUID session) {
        Binding removed = bindings.remove(session);
        Set<Couple<Frequency>> keys = frequencies(inputs.close(session));
        if (removed != null) {
            refresh(server, removed.target(), removed.members(), keys);
        }
    }

    /** Whether {@code session} is routed right now. */
    public boolean isBound(UUID session) {
        return bindings.containsKey(session);
    }

    /** Records the presses of a Linked Controller from Create's own packet handling. */
    public void accept(MinecraftServer server, UUID player, List<Couple<Frequency>> frequencies, boolean pressed) {
        int strength = pressed ? RemoteInputBook.MAX_STRENGTH : 0;
        accept(server, player, Channel.BUTTON, frequencies, index -> strength);
    }

    /**
     * Records inputs that each carry their own value, for each bound session of {@code player}: buttons as 0 or
     * 15, axes as 0..15. {@code strengths} must have one value per frequency; extra frequencies are ignored.
     */
    public void accept(MinecraftServer server, UUID player, Channel channel, List<Couple<Frequency>> frequencies,
                       List<Integer> strengths) {
        int count = Math.min(frequencies.size(), strengths.size());
        accept(server, player, channel, frequencies.subList(0, count), strengths::get);
    }

    private void accept(MinecraftServer server, UUID player, Channel channel, List<Couple<Frequency>> frequencies,
                        IntUnaryOperator strengthAt) {
        if (bindings.isEmpty()) {
            return;
        }
        long now = server.getTickCount();
        for (UUID session : new ArrayList<>(bindings.keySet())) {
            Binding binding = bindings.get(session);
            if (binding == null || !binding.player().equals(player)) {
                continue;
            }
            Set<Couple<Frequency>> changed = new HashSet<>();
            for (int i = 0; i < frequencies.size(); i++) {
                Couple<Frequency> frequency = frequencies.get(i);
                if (inputs.accept(session, new Key(channel, frequency), strengthAt.applyAsInt(i), now)) {
                    changed.add(frequency);
                }
            }
            refresh(server, binding.target(), binding.members(), changed);
        }
    }

    /**
     * Follows what joined or left each target's structure, and expires inputs that were not refreshed within
     * {@link RemoteInputBook#TIMEOUT_TICKS}. Once per tick.
     */
    public void tick(MinecraftServer server) {
        for (UUID session : new ArrayList<>(bindings.keySet())) {
            followStructure(server, session);
        }
        Map<UUID, Set<Key>> expired = inputs.expire(server.getTickCount());
        expired.forEach((session, keys) -> {
            Binding binding = bindings.get(session);
            if (binding != null) {
                refresh(server, binding.target(), binding.members(), frequencies(keys));
            }
        });
    }

    /** A part that came off falls back to its native values right away, and one that was joined gets the inputs. */
    private void followStructure(MinecraftServer server, UUID session) {
        Binding binding = bindings.get(session);
        if (binding == null) {
            return;
        }
        Set<UUID> members = membersOf(server, binding.target());
        if (members.equals(binding.members())) {
            return;
        }
        bindings.put(session, new Binding(binding.player(), binding.target(), members));
        Set<UUID> changed = new HashSet<>(members);
        changed.addAll(binding.members());
        changed.removeIf(id -> members.contains(id) && binding.members().contains(id));
        refresh(server, binding.target(), changed, frequencies(inputs.keys(session)));
    }

    /**
     * Called from the mixin on every delivery of a network value to a receiver. Only receivers of a bound
     * target's structure, on a frequency where that session has an input, see a stronger value.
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
            if (containing == null || !entry.getValue().members().contains(containing)) {
                continue;
            }
            for (Channel channel : CHANNELS) {
                strength = Math.max(strength, inputs.strongest(entry.getKey(), new Key(channel, frequency)));
            }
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

    private static Set<Couple<Frequency>> frequencies(Set<Key> keys) {
        Set<Couple<Frequency>> frequencies = new HashSet<>();
        for (Key key : keys) {
            frequencies.add(key.frequency());
        }
        return frequencies;
    }

    private static Set<UUID> membersOf(MinecraftServer server, Target target) {
        ServerLevel level = server.getLevel(target.dimension());
        return level == null ? Set.of(target.subLevelId()) : ConnectedStructure.of(level, target.subLevelId());
    }

    private static UUID containingSubLevel(ServerLevel level, IRedstoneLinkable linkable) {
        SubLevel subLevel = Sable.HELPER.getContaining(level, linkable.getLocation());
        return subLevel == null ? null : subLevel.getUniqueId();
    }

    /** Asks Create to recompute only the receivers on {@code subLevels} that are on the given frequencies. */
    private static void refresh(MinecraftServer server, Target target, Set<UUID> subLevels,
                                Set<Couple<Frequency>> frequencies) {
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
                if (!linkable.isListening() || !linkable.isAlive()) {
                    continue;
                }
                UUID containing = containingSubLevel(level, linkable);
                if (containing != null && subLevels.contains(containing)) {
                    Create.REDSTONE_LINK_NETWORK_HANDLER.updateNetworkOf(level, linkable);
                }
            }
        }
    }
}
