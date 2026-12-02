package com.radaeli.create_rc.control;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * The remote contribution of each session, keyed by frequency. Pure, so the composition and expiry rules
 * can be tested without a world: the game code gives it frequencies and ticks and reads back what changed.
 *
 * <p>An input stays for {@link #TIMEOUT_TICKS} unless it is refreshed, the same lifetime Create gives a
 * manual controller input. Strength 0 removes the input at once. Contributions of different sessions never
 * overwrite each other, so one session closing leaves the others in place.
 *
 * <p>Not thread-safe. The server thread is the only caller.
 *
 * @param <K> the frequency key
 */
public final class RemoteInputBook<K> {
    /** Same lifetime Create gives a manual controller input that stops being refreshed. */
    public static final int TIMEOUT_TICKS = 30;
    public static final int MAX_STRENGTH = 15;

    private static final class Input {
        private int strength;
        private long expiresAt;
    }

    private final Map<UUID, Map<K, Input>> sessions = new HashMap<>();

    /** Starts tracking a session. Opening a session twice keeps its inputs. */
    public void open(UUID session) {
        sessions.computeIfAbsent(Objects.requireNonNull(session, "session"), id -> new HashMap<>());
    }

    /** Stops tracking a session and drops its inputs. Returns the frequencies those inputs were on. */
    public Set<K> close(UUID session) {
        Map<K, Input> inputs = sessions.remove(session);
        return inputs == null ? Set.of() : Set.copyOf(inputs.keySet());
    }

    /** The frequencies on which {@code session} currently has an input. */
    public Set<K> keys(UUID session) {
        Map<K, Input> inputs = sessions.get(session);
        return inputs == null ? Set.of() : Set.copyOf(inputs.keySet());
    }

    /**
     * Records one input of a session. Strength is clamped to 0..15. Returns {@code true} when the value
     * stored for the frequency changed, which is when the networks on it must be recomputed. An unknown
     * session records nothing.
     */
    public boolean accept(UUID session, K key, int strength, long now) {
        Map<K, Input> inputs = sessions.get(session);
        if (inputs == null) {
            return false;
        }
        int clamped = Math.clamp(strength, 0, MAX_STRENGTH);
        if (clamped == 0) {
            return inputs.remove(key) != null;
        }
        Input input = inputs.get(key);
        boolean changed;
        if (input == null) {
            input = new Input();
            inputs.put(key, input);
            changed = true;
        } else {
            changed = input.strength != clamped;
        }
        input.strength = clamped;
        input.expiresAt = now + TIMEOUT_TICKS;
        return changed;
    }

    /**
     * Removes every input that was not refreshed in time.
     *
     * @return the frequencies that lost an input, per session; sessions with nothing expired are absent
     */
    public Map<UUID, Set<K>> expire(long now) {
        Map<UUID, Set<K>> expired = new HashMap<>();
        for (Map.Entry<UUID, Map<K, Input>> session : sessions.entrySet()) {
            Set<K> keys = new HashSet<>();
            session.getValue().entrySet().removeIf(entry -> {
                if (now >= entry.getValue().expiresAt) {
                    keys.add(entry.getKey());
                    return true;
                }
                return false;
            });
            if (!keys.isEmpty()) {
                expired.put(session.getKey(), keys);
            }
        }
        return expired;
    }

    /** The strength {@code session} contributes on {@code key}, or 0 when it has no input there. */
    public int strongest(UUID session, K key) {
        Map<K, Input> inputs = sessions.get(session);
        if (inputs == null) {
            return 0;
        }
        Input input = inputs.get(key);
        return input == null ? 0 : input.strength;
    }

    /** Number of inputs held across all sessions. */
    public int size() {
        return sessions.values().stream().mapToInt(Map::size).sum();
    }

    public void clear() {
        sessions.clear();
    }
}
