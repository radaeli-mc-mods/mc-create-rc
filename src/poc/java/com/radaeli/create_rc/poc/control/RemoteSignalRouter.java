package com.radaeli.create_rc.poc.control;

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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * POC 01. Extends one pilot's controller input to the Redstone Link receivers of a
 * single sublevel, in any dimension.
 *
 * <p>The remote contribution is never inserted into Create's networks: Create computes a
 * network's power around one actor and delivers it to every listener near that actor, so a
 * virtual transmitter would leak to neighbours. Instead the contribution is merged into the
 * value at the moment it is delivered to a receiver that belongs to the target sublevel.
 * Native propagation, including the pilot's own local input, is left untouched.
 */
public final class RemoteSignalRouter {
    /** Same lifetime Create gives a manual controller input that stops being refreshed. */
    public static final int TIMEOUT_TICKS = 30;
    public static final RemoteSignalRouter INSTANCE = new RemoteSignalRouter();

    /** Buttons and axes may share a frequency, so they expire independently. */
    public enum Channel { BUTTON, AXIS }

    public record Target(ResourceKey<Level> dimension, UUID subLevelId) {
    }

    private record InputKey(Couple<Frequency> frequency, Channel channel) {
    }

    private static final class Input {
        private int strength;
        private int expiresAt;
    }

    private static final class Session {
        private final Target target;
        private final Map<InputKey, Input> inputs = new HashMap<>();

        private Session(Target target) {
            this.target = target;
        }
    }

    private final Map<UUID, Session> sessions = new HashMap<>();

    private RemoteSignalRouter() {
    }

    public void open(MinecraftServer server, UUID pilot, Target target) {
        close(server, pilot);
        sessions.put(pilot, new Session(target));
    }

    public void close(MinecraftServer server, UUID pilot) {
        Session session = sessions.remove(pilot);
        if (session == null) {
            return;
        }
        Set<Couple<Frequency>> affected = new HashSet<>();
        session.inputs.keySet().forEach(key -> affected.add(key.frequency()));
        refresh(server, session.target, affected);
    }

    /** Records one input packet of a pilot. Ignored for players without a session. */
    public void accept(MinecraftServer server, UUID pilot, Channel channel,
                       List<Couple<Frequency>> frequencies, List<Integer> strengths) {
        Session session = sessions.get(pilot);
        if (session == null) {
            return;
        }
        Set<Couple<Frequency>> changed = new HashSet<>();
        for (int i = 0; i < frequencies.size(); i++) {
            InputKey key = new InputKey(frequencies.get(i), channel);
            int strength = Math.clamp(strengths.get(i), 0, 15);
            Input input = session.inputs.get(key);
            if (strength == 0) {
                if (input != null) {
                    session.inputs.remove(key);
                    changed.add(key.frequency());
                }
                continue;
            }
            if (input == null) {
                input = new Input();
                session.inputs.put(key, input);
            }
            if (input.strength != strength) {
                input.strength = strength;
                changed.add(key.frequency());
            }
            input.expiresAt = server.getTickCount() + TIMEOUT_TICKS;
        }
        refresh(server, session.target, changed);
    }

    public void tick(MinecraftServer server) {
        for (Session session : sessions.values()) {
            Set<Couple<Frequency>> expired = new HashSet<>();
            Iterator<Map.Entry<InputKey, Input>> inputs = session.inputs.entrySet().iterator();
            while (inputs.hasNext()) {
                Map.Entry<InputKey, Input> entry = inputs.next();
                if (server.getTickCount() >= entry.getValue().expiresAt) {
                    expired.add(entry.getKey().frequency());
                    inputs.remove();
                }
            }
            refresh(server, session.target, expired);
        }
    }

    /** Called from the mixin on every delivery of a network value to a receiver. */
    public int combine(LevelAccessor world, IRedstoneLinkable listener, int nativeStrength) {
        if (sessions.isEmpty() || nativeStrength >= 15 || !(world instanceof ServerLevel level)) {
            return nativeStrength;
        }
        int strength = nativeStrength;
        Couple<Frequency> frequency = null;
        UUID containing = null;
        boolean resolved = false;
        for (Session session : sessions.values()) {
            if (!session.target.dimension().equals(level.dimension()) || session.inputs.isEmpty()) {
                continue;
            }
            if (!resolved) {
                frequency = listener.getNetworkKey();
                containing = containingSubLevel(level, listener);
                resolved = true;
            }
            if (!session.target.subLevelId().equals(containing)) {
                continue;
            }
            for (Map.Entry<InputKey, Input> entry : session.inputs.entrySet()) {
                if (entry.getKey().frequency().equals(frequency)) {
                    strength = Math.max(strength, entry.getValue().strength);
                }
            }
        }
        return strength;
    }

    public int sessionCount() {
        return sessions.size();
    }

    /** Server shutdown: levels are going away, so nothing is refreshed. */
    public void clear() {
        sessions.clear();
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
