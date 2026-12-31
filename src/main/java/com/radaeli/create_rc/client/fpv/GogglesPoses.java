package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.client.transmitter.TransmitterPoses;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.goggles.GogglesMotion;
import com.radaeli.create_rc.fpv.goggles.GogglesPutOn;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Where every player's goggles are on this client, and how they are moving, from what the server tells
 * ({@link com.radaeli.create_rc.fpv.net.FpvPayloads.GogglesPose}) and, for the local player, from the FPV key.
 *
 * <p>The local player's lowering is predicted: the arm starts as soon as the key is pressed and waits with the
 * hand on the goggles ({@link GogglesMotion#GRAB_TICK}) until the server answers. An answered start carries on
 * from there; a refused one turns into a tap. Raising is not predicted from a server answer: the view is dropped
 * at once, as before, and the goggles go up with it. While the local player's goggles move, the key is ignored.
 *
 * <p>Time is real time, so the animation is as smooth as the frame rate. Players with the goggles up and still
 * are not kept. Client thread only.
 */
public final class GogglesPoses {
    private static final float TICK_MILLIS = 50F;
    /** Without an answer for this long, a predicted lowering gives up as a tap. */
    private static final float PENDING_TIMEOUT_TICKS = 30F;
    /** The goggles being put on are on the player's head by then. */
    private static final float EQUIPMENT_TIMEOUT_TICKS = 5F;

    private static final class Entry {
        private GogglesMotion motion;
        private long start;
        private boolean pending;
        private boolean locked;

        private Entry(GogglesMotion motion, long start) {
            this.motion = motion;
            this.start = start;
            this.locked = !motion.animated();
        }

        private float ticks(long now) {
            return (now - start) / TICK_MILLIS;
        }

        private GogglesMotion.Frame frame(long now) {
            float t = ticks(now);
            return pending ? GogglesMotion.LOWER.sample(Math.min(t, GogglesMotion.GRAB_TICK)) : motion.sample(t);
        }

        private boolean moving(long now) {
            return pending || motion.animated() && ticks(now) < motion.length();
        }

        /** Carries on from {@code tick} of the new motion, or from now if it is not that far yet. */
        private void continueAs(GogglesMotion next, float tick, long now) {
            float t = ticks(now);
            motion = next;
            pending = false;
            if (t > tick) {
                start = now - (long) (tick * TICK_MILLIS);
            }
            locked = next.lockTick() < 0F || ticks(now) >= next.lockTick();
        }
    }

    private static final Map<UUID, Entry> ENTRIES = new HashMap<>();
    /** The FPV engage sound waits for the local player's goggles to lock over the eyes. */
    private static boolean engageWhenDown;

    private GogglesPoses() {
    }

    /** The pose of {@code player}'s goggles now. */
    public static GogglesMotion.Frame frame(UUID player) {
        Entry entry = ENTRIES.get(player);
        return entry == null ? GogglesMotion.Frame.UP : entry.frame(Util.getMillis());
    }

    /**
     * The arm that handles the goggles: the free one, opposite the main arm. While the transmitter is up, the left
     * hand holds it, so the right hand leaves its stick for the goggles.
     */
    public static HumanoidArm reachingArm(Player player) {
        if (TransmitterPoses.inUse(player.getUUID())) {
            return HumanoidArm.RIGHT;
        }
        return player.getMainArm().getOpposite();
    }

    /**
     * How {@code player} is putting the goggles on, or {@code null} while they are not. The transmitter has the first
     * claim on the hands: with it in them, the goggles are simply on.
     */
    @Nullable
    public static GogglesPutOn.Pose putOn(UUID player) {
        Entry entry = ENTRIES.get(player);
        long now = Util.getMillis();
        return entry == null || !entry.motion.putsOn() || !entry.moving(now) || TransmitterPoses.handsBusy(player)
                ? null : GogglesPutOn.sample(entry.ticks(now));
    }

    /** While {@link #putOn}, whether the right hand brings them and the left one takes the strap. */
    public static boolean putsOnWithRight(UUID player) {
        Entry entry = ENTRIES.get(player);
        return entry == null || entry.motion != GogglesMotion.PUT_ON_LEFT;
    }

    /* The local player. */

    /** The local player's goggles while they move, or {@code null} while they are still. */
    @Nullable
    public static GogglesMotion.Frame ownMovingFrame() {
        Entry entry = own();
        long now = Util.getMillis();
        return entry == null || entry.motion.putsOn() || !entry.moving(now) ? null : entry.frame(now);
    }

    /** How much of the screen the local player's moving goggles cover, or -1 while they do not move. */
    public static float ownCurtain() {
        GogglesMotion.Frame frame = ownMovingFrame();
        return frame == null ? -1F : frame.curtain();
    }

    /** Whether the player's own view stays: the goggles are moving and do not cover the eyes yet. */
    public static boolean holdsOwnView() {
        float curtain = ownCurtain();
        return curtain >= 0F && curtain < 1F;
    }

    /**
     * The FPV key was pressed. Starts the local player's motion and returns whether to tell the server; false
     * while the goggles are still moving, when the key is ignored.
     *
     * @param stopping whether the key ends a view (otherwise it asks for one)
     */
    static boolean toggle(boolean stopping) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return true;
        }
        UUID id = player.getUUID();
        Entry entry = ENTRIES.get(id);
        long now = Util.getMillis();
        if (entry != null && entry.moving(now)) {
            return false;
        }
        if (FpvGoggles.worn(player).isEmpty()) {
            return true;
        }
        if (stopping) {
            if (entry != null && entry.motion.endsDown()) {
                ENTRIES.put(id, new Entry(GogglesMotion.RAISE, now));
            }
        } else if (entry == null) {
            Entry predicted = new Entry(GogglesMotion.LOWER, now);
            predicted.pending = true;
            ENTRIES.put(id, predicted);
        }
        return true;
    }

    /** Whether the engage sound of a view that just started should wait for the goggles to lock. */
    static boolean engageWhenDown() {
        Entry entry = own();
        long now = Util.getMillis();
        if (entry != null && (entry.pending || entry.motion == GogglesMotion.LOWER && !entry.locked)
                && entry.moving(now)) {
            engageWhenDown = true;
            return true;
        }
        return false;
    }

    /**
     * The local player put the goggles on from the hand. They are on the head at once on this client, so the motion
     * starts with them; waiting for the server would show them at rest on the head first.
     */
    public static void puttingOn(UUID player, boolean rightHand) {
        apply(player, rightHand ? GogglesMotion.PUT_ON_RIGHT : GogglesMotion.PUT_ON_LEFT);
    }

    /* From the server. */

    public static void apply(UUID id, GogglesMotion motion) {
        long now = Util.getMillis();
        Entry entry = ENTRIES.get(id);
        ClientLevel level = Minecraft.getInstance().level;
        Player player = level == null ? null : level.getPlayerByUUID(id);
        boolean animate = motion.animated() && player != null && !FpvGoggles.worn(player).isEmpty();
        switch (motion) {
            case LOWER -> {
                if (entry != null && entry.pending) {
                    entry.continueAs(GogglesMotion.LOWER, GogglesMotion.GRAB_TICK, now);
                } else if (entry == null || !entry.motion.endsDown()) {
                    ENTRIES.put(id, new Entry(animate ? GogglesMotion.LOWER : GogglesMotion.SET_DOWN, now));
                }
            }
            case TAP -> {
                if (entry != null && entry.pending) {
                    entry.continueAs(GogglesMotion.TAP, GogglesMotion.TOUCH_TICK, now);
                } else if (entry == null && animate) {
                    ENTRIES.put(id, new Entry(GogglesMotion.TAP, now));
                }
            }
            case RAISE, RAISE_FORCED -> {
                if (entry == null) {
                    return;
                }
                if (entry.pending) {
                    // The key stopped a session this client did not know about yet: the goggles never came down.
                    entry.continueAs(GogglesMotion.TAP, GogglesMotion.TOUCH_TICK, now);
                } else if (entry.motion.endsDown()) {
                    if (!animate) {
                        ENTRIES.remove(id);
                        return;
                    }
                    float hinge = entry.frame(now).hinge();
                    ENTRIES.put(id, new Entry(motion, now - (long) (motion.timeAtHinge(hinge) * TICK_MILLIS)));
                }
            }
            case PUT_ON_RIGHT, PUT_ON_LEFT -> {
                if (entry != null && entry == own() && entry.motion == motion && entry.moving(now)) {
                    return; // the echo of what was started here
                }
                // The goggles may still be on their way here: the equipment is told at the end of the tick.
                if (player != null && (entry == null || !entry.motion.endsDown())) {
                    ENTRIES.put(id, new Entry(motion, now));
                }
            }
            case SET_DOWN -> {
                if (entry == null || !entry.motion.endsDown()) {
                    ENTRIES.put(id, new Entry(GogglesMotion.SET_DOWN, now));
                }
            }
            case SET_UP -> {
                if (entry != null && !(entry.moving(now) && !entry.motion.endsDown())) {
                    ENTRIES.remove(id);
                }
            }
        }
    }

    /** For the visual review: {@code motion} as it is {@code tick} ticks after its start. */
    public static void applyAt(UUID id, GogglesMotion motion, float tick) {
        ENTRIES.put(id, new Entry(motion, Util.getMillis() - (long) (tick * TICK_MILLIS)));
    }

    /* Ticking. */

    static void tick() {
        long now = Util.getMillis();
        Iterator<Map.Entry<UUID, Entry>> iterator = ENTRIES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Entry> next = iterator.next();
            Entry entry = next.getValue();
            if (entry.pending && entry.ticks(now) > PENDING_TIMEOUT_TICKS) {
                entry.continueAs(GogglesMotion.TAP, GogglesMotion.TOUCH_TICK, now);
            }
            if (entry.motion.putsOn() && entry.ticks(now) > EQUIPMENT_TIMEOUT_TICKS && !wears(next.getKey())) {
                // Taken off, or never put on.
                iterator.remove();
                continue;
            }
            if (!entry.locked && !entry.pending && entry.ticks(now) >= entry.motion.lockTick()) {
                entry.locked = true;
                locked(next.getKey(), entry.motion);
            }
            if (!entry.moving(now) && !entry.motion.endsDown()) {
                iterator.remove();
            }
        }
    }

    private static boolean wears(UUID id) {
        ClientLevel level = Minecraft.getInstance().level;
        Player player = level == null ? null : level.getPlayerByUUID(id);
        return player != null && !FpvGoggles.worn(player).isEmpty();
    }

    /** The goggles clicked into place, or the hand touched them. */
    private static void locked(UUID id, GogglesMotion motion) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        Player player = level == null ? null : level.getPlayerByUUID(id);
        if (player != null) {
            SoundEvent sound = motion == GogglesMotion.TAP
                    ? SoundEvents.ARMOR_EQUIP_GENERIC.value() : motion.putsOn()
                    ? SoundEvents.ARMOR_EQUIP_LEATHER.value() : SoundEvents.ARMOR_EQUIP_IRON.value();
            float pitch = switch (motion) {
                case LOWER -> 1.3F;
                case TAP -> 1.7F;
                case PUT_ON_RIGHT, PUT_ON_LEFT -> 1.25F;
                default -> 1.6F;
            };
            float volume = motion == GogglesMotion.LOWER || motion.putsOn() ? 0.5F : 0.35F;
            level.playLocalSound(player.getX(), player.getEyeY(), player.getZ(), sound, SoundSource.PLAYERS,
                    volume, pitch, false);
        }
        if (minecraft.player != null && id.equals(minecraft.player.getUUID()) && motion == GogglesMotion.LOWER
                && engageWhenDown) {
            engageWhenDown = false;
            if (RemoteView.isOpen()) {
                FpvClientPayloads.playEngage();
            }
        }
    }

    static void clear() {
        ENTRIES.clear();
        GogglesArms.clear();
        engageWhenDown = false;
    }

    @Nullable
    private static Entry own() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null ? null : ENTRIES.get(player.getUUID());
    }
}
