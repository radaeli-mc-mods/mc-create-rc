package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.transmitter.StickInput;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
import com.radaeli.create_rc.transmitter.Transmitters;
import com.radaeli.create_rc.transmitter.net.TransmitterPayloads;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Where every player's transmitter is on this client, how it moves and where its sticks point, from what the
 * server tells ({@link TransmitterPayloads.Pose}, {@link TransmitterPayloads.Sticks}) and, for the local player,
 * from the interaction key and the keys that drive the sticks.
 *
 * <p>The local player's key is predicted: the motion starts at once and the server's echo of the same motion is
 * not replayed. Any other answer from the server wins. Players whose transmitter hangs still are not kept. Time is
 * real time, so the animation is as smooth as the frame rate. Client thread only.
 */
public final class TransmitterPoses {
    private static final float TICK_MILLIS = 50F;

    private static final class Entry {
        private final TransmitterMotion motion;
        private final long start;
        private final boolean rightHand;
        private int soundsPlayed;

        private Entry(TransmitterMotion motion, long start, boolean rightHand) {
            this.motion = motion;
            this.start = start;
            this.rightHand = rightHand;
        }

        private float ticks(long now) {
            return (now - start) / TICK_MILLIS;
        }

        private boolean moving(long now) {
            return motion.animated() && ticks(now) < motion.length();
        }
    }

    /** The sticks drawn for a player: where the keys point, and where the easing has got to. */
    private static final class Sticks {
        private byte target = StickInput.CENTRED;
        private final float[] drawn = new float[4];
        private long updated = Util.getMillis();

        private float[] advance(long now) {
            float seconds = (now - updated) / 1000F;
            updated = now;
            for (int i = 0; i < 4; i++) {
                drawn[i] = StickInput.approach(drawn[i], StickInput.unpack(target, i), seconds);
            }
            return drawn;
        }
    }

    private static final Map<UUID, Entry> ENTRIES = new HashMap<>();
    private static final Map<UUID, Sticks> STICKS = new HashMap<>();
    private static final float[] CENTRED = new float[4];

    private TransmitterPoses() {
    }

    /** The pose of {@code player}'s transmitter now; hanging when nothing moves it. */
    public static TransmitterMotion.Frame frame(UUID player) {
        Entry entry = ENTRIES.get(player);
        return entry == null ? TransmitterMotion.Frame.HANGING : entry.motion.sample(entry.ticks(Util.getMillis()));
    }

    /** For {@link TransmitterMotion#EQUIP}, whether the right hand brings the transmitter to the chest. */
    public static boolean equipsWithRight(UUID player) {
        Entry entry = ENTRIES.get(player);
        return entry == null || entry.rightHand;
    }

    /** The drawn sticks of {@code player}: left x, left y, right x, right y, each -1 to 1. */
    public static float[] sticks(UUID player) {
        Sticks sticks = STICKS.get(player);
        return sticks == null ? CENTRED : sticks.advance(Util.getMillis());
    }

    /** Whether {@code player}'s transmitter is in use or on its way up or down. */
    public static boolean inUse(UUID player) {
        Entry entry = ENTRIES.get(player);
        if (entry == null) {
            return false;
        }
        return entry.motion.endsActive() || entry.motion == TransmitterMotion.DEACTIVATE && entry.moving(Util.getMillis());
    }

    /** Whether {@code player}'s transmitter is up and in use, its motion over. */
    public static boolean steadyInUse(UUID player) {
        Entry entry = ENTRIES.get(player);
        return entry != null && entry.motion.endsActive() && !entry.moving(Util.getMillis());
    }

    /* The local player. */

    /** Whether the local player's transmitter takes the input: from the key that raises it until it is lowered. */
    public static boolean ownCaptures() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        Entry entry = ENTRIES.get(player.getUUID());
        return entry != null && entry.motion.endsActive();
    }

    /** The local player's transmitter pose, or {@code null} when it hangs still. */
    @Nullable
    public static TransmitterMotion.Frame ownFrame() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player == null || !ENTRIES.containsKey(player.getUUID()) ? null : frame(player.getUUID());
    }

    /** The interaction key was pressed: the motion starts here and the server is told; ignored while moving. */
    static void toggle() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || Transmitters.worn(player).isEmpty()) {
            return;
        }
        UUID id = player.getUUID();
        Entry entry = ENTRIES.get(id);
        long now = Util.getMillis();
        if (entry != null && entry.moving(now)) {
            return;
        }
        boolean up = entry == null || !entry.motion.endsActive();
        ENTRIES.put(id, new Entry(up ? TransmitterMotion.ACTIVATE : TransmitterMotion.DEACTIVATE, now, true));
        if (!up) {
            ownSticks(StickInput.CENTRED);
        }
        PacketDistributor.sendToServer(TransmitterPayloads.Toggle.INSTANCE);
    }

    /** The local player's sticks; sent to the server only when they change. */
    static void ownSticks(byte state) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        Sticks sticks = STICKS.computeIfAbsent(player.getUUID(), id -> new Sticks());
        if (sticks.target != state) {
            sticks.advance(Util.getMillis());
            sticks.target = state;
            PacketDistributor.sendToServer(new TransmitterPayloads.Sticks(player.getUUID(), state));
        }
    }

    /* From the server. */

    static void apply(UUID id, TransmitterMotion motion, boolean rightHand) {
        long now = Util.getMillis();
        Entry entry = ENTRIES.get(id);
        LocalPlayer own = Minecraft.getInstance().player;
        boolean predicted = own != null && id.equals(own.getUUID()) && entry != null && entry.motion == motion
                && entry.moving(now);
        if (predicted) {
            return;
        }
        if (!motion.endsActive()) {
            setSticks(id, StickInput.CENTRED);
        }
        if (motion == TransmitterMotion.SET_HANG) {
            ENTRIES.remove(id);
            return;
        }
        ClientLevel level = Minecraft.getInstance().level;
        Player player = level == null ? null : level.getPlayerByUUID(id);
        if (motion.animated() && player == null) {
            motion = motion.endsActive() ? TransmitterMotion.SET_ACTIVE : TransmitterMotion.SET_HANG;
            if (motion == TransmitterMotion.SET_HANG) {
                ENTRIES.remove(id);
                return;
            }
        }
        ENTRIES.put(id, new Entry(motion, now, rightHand));
    }

    static void setSticks(UUID id, byte state) {
        Sticks sticks = STICKS.computeIfAbsent(id, key -> new Sticks());
        sticks.advance(Util.getMillis());
        sticks.target = state;
    }

    /* Ticking. */

    static void tick() {
        long now = Util.getMillis();
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        Iterator<Map.Entry<UUID, Entry>> iterator = ENTRIES.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Entry> next = iterator.next();
            Entry entry = next.getValue();
            Player player = level == null ? null : level.getPlayerByUUID(next.getKey());
            float[] ticks = entry.motion.soundTicks();
            while (entry.soundsPlayed < ticks.length && entry.ticks(now) >= ticks[entry.soundsPlayed]) {
                if (player != null) {
                    sound(level, player, entry.motion, entry.soundsPlayed);
                }
                entry.soundsPlayed++;
            }
            // The equipment of other players may arrive a little after the motion that put it on.
            boolean gone = player != null && Transmitters.worn(player).isEmpty() && entry.ticks(now) > 10F;
            if (!entry.moving(now) && !entry.motion.endsActive() || gone) {
                iterator.remove();
            }
        }
        STICKS.keySet().removeIf(id -> !ENTRIES.containsKey(id));
    }

    private static void sound(ClientLevel level, Player player, TransmitterMotion motion, int index) {
        SoundEvent sound;
        float pitch;
        float volume = 0.4F;
        if (motion == TransmitterMotion.EQUIP) {
            sound = index == 0 ? SoundEvents.ARMOR_EQUIP_LEATHER.value() : SoundEvents.ARMOR_EQUIP_CHAIN.value();
            pitch = index == 0 ? 1.2F : 1.4F;
        } else if (motion == TransmitterMotion.ACTIVATE || index == 0) {
            sound = SoundEvents.CHAIN_PLACE;
            pitch = motion == TransmitterMotion.ACTIVATE ? 1.9F : 1.6F;
            volume = 0.3F;
        } else {
            sound = SoundEvents.ARMOR_EQUIP_CHAIN.value();
            pitch = 1.5F;
        }
        level.playLocalSound(player.getX(), player.getY() + 1.1, player.getZ(), sound, SoundSource.PLAYERS, volume, pitch,
                false);
    }

    static void clear() {
        ENTRIES.clear();
        STICKS.clear();
    }
}
