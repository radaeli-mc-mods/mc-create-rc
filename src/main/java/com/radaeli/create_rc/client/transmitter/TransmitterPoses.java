package com.radaeli.create_rc.client.transmitter;

import com.radaeli.create_rc.transmitter.StickInput;
import com.radaeli.create_rc.transmitter.control.ControlLayout;
import com.radaeli.create_rc.transmitter.control.ControlSignals;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
import com.radaeli.create_rc.transmitter.TransmitterTier;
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

import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Where every player's transmitter is on this client, how it moves and where its sticks point, from what the
 * server tells ({@link TransmitterPayloads.Pose}, {@link TransmitterPayloads.Input}) and, for the local player,
 * from the interaction key and the controller ({@link TransmitterController}).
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
        /** The tier worn, which shapes the motion; the equipment of other players may arrive after the motion. */
        private TransmitterTier tier;
        private int soundsPlayed;

        private Entry(TransmitterMotion motion, long start, boolean rightHand, @Nullable TransmitterTier tier) {
            this.motion = motion;
            this.start = start;
            this.rightHand = rightHand;
            this.tier = tier == null ? TransmitterTier.INTERMEDIATE : tier;
        }

        private float ticks(long now) {
            return (now - start) / TICK_MILLIS;
        }

        private boolean moving(long now) {
            return motion.animated() && ticks(now) < motion.length(tier);
        }
    }

    /**
     * The input of a player's transmitter: the targets the client reported (a button mask and axis bytes) and what
     * is drawn, eased towards them like a spring so a key sinks over a few frames instead of snapping.
     */
    private static final class InputState {
        private long buttons;
        private byte[] target = new byte[0];
        private final float[] axes = new float[ControlLayout.KEYPAD_KEYS];
        private final float[] presses = new float[ControlSignals.MAX_BUTTONS + 1];
        private final float[] sticks = new float[4];
        private long updated = Util.getMillis();

        private void advance(long now, ControlLayout layout) {
            float seconds = (now - updated) / 1000F;
            updated = now;
            for (int i = 0; i < layout.axisCount(); i++) {
                float want = i < target.length ? target[i] / (float) ControlSignals.MAX : 0F;
                axes[i] = StickInput.approach(axes[i], want, seconds);
            }
            for (int i = 0; i < layout.buttonCount(); i++) {
                presses[i] = StickInput.approach(presses[i], ControlSignals.bit(buttons, i) ? 1F : 0F, seconds);
            }
            for (int i = 0; i < SHAPE.length; i++) {
                int axis = layout.axisIndex(SHAPE[i]);
                sticks[i] = axis < 0 ? 0F : axes[axis];
            }
        }
    }

    private static final String[] SHAPE = {"left_x", "left_y", "right_x", "right_y"};

    private static final Map<UUID, Entry> ENTRIES = new HashMap<>();
    private static final Map<UUID, InputState> INPUTS = new HashMap<>();
    private static final float[] CENTRED = new float[4];
    private static final byte[] NO_AXES = new byte[0];
    private static long ownSent;
    private static byte[] ownSentAxes = NO_AXES;
    private static int sinceSent;

    private TransmitterPoses() {
    }

    /** The pose of {@code player}'s transmitter now; hanging when nothing moves it. */
    public static TransmitterMotion.Frame frame(UUID player) {
        Entry entry = ENTRIES.get(player);
        return entry == null ? TransmitterMotion.Frame.HANGING : entry.motion.sample(entry.tier, entry.ticks(Util.getMillis()));
    }

    /** For {@link TransmitterMotion#EQUIP}, whether the right hand brings the transmitter to the chest. */
    public static boolean equipsWithRight(UUID player) {
        Entry entry = ENTRIES.get(player);
        return entry == null || entry.rightHand;
    }

    /** The drawn sticks of {@code player}: left x, left y, right x, right y, each -1 to 1 (0 where the tier has none). */
    public static float[] sticks(UUID player) {
        InputState state = advanced(player);
        return state == null ? CENTRED : state.sticks;
    }

    /** The buttons held by {@code player} now, one bit per button of the tier's {@link ControlLayout} (not eased). */
    public static long buttons(UUID player) {
        InputState state = INPUTS.get(player);
        return state == null ? 0L : state.buttons;
    }

    /** The drawn axes of {@code player}, in the order of the tier's layout, each -1 to 1 (eased); empty at rest. */
    public static float[] axes(UUID player) {
        InputState state = advanced(player);
        return state == null ? CENTRED : state.axes;
    }

    /** The eased signed value (-1 to 1) of the axis {@code id} of {@code player}'s transmitter, 0 when it has none. */
    public static float axis(UUID player, String id) {
        InputState state = advanced(player);
        Entry entry = ENTRIES.get(player);
        if (state == null || entry == null) {
            return 0F;
        }
        int index = ControlLayout.of(entry.tier).axisIndex(id);
        return index < 0 ? 0F : state.axes[index];
    }

    /**
     * How far the control {@code id} (a button, a trigger or a stick direction as in the layout) of {@code player}'s
     * transmitter is pressed, 0 to 1, eased.
     */
    public static float press(UUID player, String id) {
        InputState state = advanced(player);
        Entry entry = ENTRIES.get(player);
        if (state == null || entry == null) {
            return 0F;
        }
        ControlLayout layout = ControlLayout.of(entry.tier);
        int button = layout.buttonIndex(id);
        if (button >= 0) {
            return state.presses[button];
        }
        int axis = layout.axisIndex(id);
        return axis < 0 ? 0F : Math.abs(state.axes[axis]);
    }

    /** Whether the button {@code id} of {@code player}'s transmitter is held (not eased). */
    public static boolean held(UUID player, String id) {
        Entry entry = ENTRIES.get(player);
        InputState state = INPUTS.get(player);
        if (state == null || entry == null) {
            return false;
        }
        int button = ControlLayout.of(entry.tier).buttonIndex(id);
        return button >= 0 && ControlSignals.bit(state.buttons, button);
    }

    @Nullable
    private static InputState advanced(UUID player) {
        InputState state = INPUTS.get(player);
        Entry entry = ENTRIES.get(player);
        if (state == null || entry == null) {
            return null;
        }
        state.advance(Util.getMillis(), ControlLayout.of(entry.tier));
        return state;
    }

    /** How bright the blinking tips of {@code player}'s antennas are now, if the transmitter is connected. */
    static float beacon(UUID player) {
        Entry entry = ENTRIES.get(player);
        return entry == null ? 0F : entry.motion.beacon(entry.tier, entry.ticks(Util.getMillis()));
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

    /** Whether the hands of {@code player} are on the transmitter, or it is being put on. */
    public static boolean handsBusy(UUID player) {
        Entry entry = ENTRIES.get(player);
        return entry != null && (inUse(player) || entry.moving(Util.getMillis()));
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
        ENTRIES.put(id, new Entry(up ? TransmitterMotion.ACTIVATE : TransmitterMotion.DEACTIVATE, now, true,
                Transmitters.wornTier(player)));
        if (!up) {
            ownInput(0L, NO_AXES);
        }
        PacketDistributor.sendToServer(TransmitterPayloads.Toggle.INSTANCE);
    }

    /**
     * The local player's input this tick: shown at once, and sent to the server when it changes and, while anything
     * is held, every {@link TransmitterPayloads.Input#REFRESH_TICKS} ticks so the server's expiry does not cut it.
     */
    static void ownInput(long buttons, byte[] axes) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        boolean rest = buttons == 0L && allZero(axes);
        byte[] sent = rest ? NO_AXES : axes;
        InputState state = INPUTS.computeIfAbsent(player.getUUID(), id -> new InputState());
        Entry entry = ENTRIES.get(player.getUUID());
        if (entry != null) {
            state.advance(Util.getMillis(), ControlLayout.of(entry.tier));
        }
        state.buttons = buttons;
        state.target = sent;
        sinceSent++;
        boolean changed = buttons != ownSent || !Arrays.equals(sent, ownSentAxes);
        if (changed || !rest && sinceSent >= TransmitterPayloads.Input.REFRESH_TICKS) {
            ownSent = buttons;
            ownSentAxes = sent.clone();
            sinceSent = 0;
            PacketDistributor.sendToServer(new TransmitterPayloads.Input(player.getUUID(), buttons, sent));
        }
    }

    private static boolean allZero(byte[] axes) {
        for (byte value : axes) {
            if (value != 0) {
                return false;
            }
        }
        return true;
    }

    /** The local player put a transmitter on from the hand; the server's echo is not replayed. */
    public static void puttingOn(UUID player, boolean rightHand) {
        apply(player, TransmitterMotion.EQUIP, rightHand);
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
            setInput(id, 0L, NO_AXES);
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
        ENTRIES.put(id, new Entry(motion, now, rightHand, player == null ? null : Transmitters.wornTier(player)));
    }

    /** The input of another player, from the server. */
    static void setInput(UUID id, long buttons, byte[] axes) {
        InputState state = INPUTS.computeIfAbsent(id, key -> new InputState());
        Entry entry = ENTRIES.get(id);
        if (entry != null) {
            state.advance(Util.getMillis(), ControlLayout.of(entry.tier));
        }
        state.buttons = buttons;
        state.target = axes;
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
            TransmitterTier worn = player == null ? null : Transmitters.wornTier(player);
            if (worn != null && entry.soundsPlayed == 0
                    && entry.ticks(now) < (entry.motion == TransmitterMotion.EQUIP ? 5F : 1F)) {
                entry.tier = worn;
            }
            TransmitterMotion.Cue[] cues = entry.motion.cues(entry.tier);
            // To the nearest tick: a click is heard as it is seen, not up to a tick late.
            while (entry.soundsPlayed < cues.length && entry.ticks(now) + 0.5F >= cues[entry.soundsPlayed].tick()) {
                if (player != null) {
                    sound(level, player, cues[entry.soundsPlayed].sound());
                }
                entry.soundsPlayed++;
            }
            // The equipment of other players may arrive a little after the motion that put it on.
            boolean gone = player != null && Transmitters.worn(player).isEmpty() && entry.ticks(now) > 10F;
            if (!entry.moving(now) && !entry.motion.endsActive() || gone) {
                iterator.remove();
            }
        }
        INPUTS.keySet().removeIf(id -> !ENTRIES.containsKey(id));
    }

    private static void sound(ClientLevel level, Player player, TransmitterMotion.Sound cue) {
        switch (cue) {
            case STRAP_ON -> play(level, player, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.4F, 1.2F);
            case LANDED -> play(level, player, SoundEvents.ARMOR_EQUIP_CHAIN.value(), 0.4F, 1.4F);
            case ANTENNA_OUT -> play(level, player, SoundEvents.CHAIN_PLACE, 0.3F, 1.9F);
            case ANTENNA_IN -> play(level, player, SoundEvents.CHAIN_PLACE, 0.3F, 1.6F);
            case BUTTON_PRESSED -> play(level, player, SoundEvents.STONE_BUTTON_CLICK_ON, 0.35F, 0.9F);
            case ANTENNAS_FIRED -> play(level, player, SoundEvents.PISTON_EXTEND, 0.12F, 2F);
            // The tips lighting up.
            case POWERED -> play(level, player, SoundEvents.AMETHYST_BLOCK_CHIME, 0.35F, 1.5F);
            case KEYPAD_OPEN -> play(level, player, SoundEvents.WOODEN_TRAPDOOR_OPEN, 0.25F, 1.6F);
            // The lid on the case, and its latch catching.
            case KEYPAD_CLOSED -> {
                play(level, player, SoundEvents.WOODEN_TRAPDOOR_CLOSE, 0.25F, 1.6F);
                play(level, player, SoundEvents.STONE_BUTTON_CLICK_ON, 0.4F, 1.5F);
            }
            case BUTTON_OUT -> play(level, player, SoundEvents.ITEM_PICKUP, 0.2F, 0.9F);
            default -> play(level, player, SoundEvents.ARMOR_EQUIP_CHAIN.value(), 0.4F, 1.5F);
        }
    }

    private static void play(ClientLevel level, Player player, SoundEvent sound, float volume, float pitch) {
        level.playLocalSound(player.getX(), player.getY() + 1.1, player.getZ(), sound, SoundSource.PLAYERS, volume, pitch,
                false);
    }

    static void clear() {
        ENTRIES.clear();
        INPUTS.clear();
        ownSent = 0L;
        ownSentAxes = NO_AXES;
        sinceSent = 0;
    }
}
