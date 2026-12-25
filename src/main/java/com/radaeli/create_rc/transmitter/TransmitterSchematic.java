package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.transmitter.control.ControlLayout;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The flat drawing of each transmitter tier, seen from above as the player holds it: x to the right, z down (the
 * antenna end at the top, the edge facing the player at the bottom), in the model pixels of the
 * {@code blockbench/transmitter-t<N>} models. Every part is the x/z extent of its cube there (TransmitterSchematicTest
 * reads the models to keep them equal), so the drawing shows the controls where they really are.
 *
 * <p>Each control is a {@link Zone}: the area that stands for one slot of the {@link ControlLayout} (a button, or one
 * direction of an axis). A stick's 3x3 cap is split in a 3x3 grid: the middle of each side is a direction, the centre
 * is the stick's click on the tiers that have one. The T3 case is drawn open, its lid with the keypad laid flat behind
 * the body, as if the hinge turned all the way. Every slot of a tier has exactly one zone (TransmitterSchematicTest), so the choosing screen can offer
 * them all and a HUD can light any of them. Pure: no Minecraft classes.
 *
 * <p>The FPV HUD draws the other controllers it pilots with the same parts: {@link #LINKED} (Create's Linked
 * Controller, its six keys) and {@link #TWEAKED} (Create: Tweaked Controllers, a gamepad), whose zones are named
 * after their own inputs and have no tier.
 */
public final class TransmitterSchematic {
    /**
     * What a drawn part is, for its look; zones are always controls. {@code MAST} is one stowed section of a
     * telescopic antenna (1 unit long), {@code PAD} the hub of a directional pad (no control of its own) and
     * {@code PAD_ARM} one of its four arms (a control).
     */
    public enum Kind { BODY, CHEEK, KEYPAD_PLATE, ANTENNA, MAST, STICK, PAD, KEY, PAD_ARM, SWITCH, TRIGGER, PADDLE, KEYPAD_KEY, STICK_ZONE }

    /** An axis-aligned area in model pixels, {@code x1 <= x2}, {@code z1 <= z2}. */
    public record Rect(float x1, float z1, float x2, float z2) {
        public float width() {
            return x2 - x1;
        }

        public float height() {
            return z2 - z1;
        }

        public float centerX() {
            return (x1 + x2) / 2F;
        }

        public float centerZ() {
            return (z1 + z2) / 2F;
        }

        public boolean contains(float x, float z) {
            return x >= x1 && x < x2 && z >= z1 && z < z2;
        }

        /** The same area grown by {@code margin} on every side. */
        public Rect grow(float margin) {
            return new Rect(x1 - margin, z1 - margin, x2 + margin, z2 + margin);
        }

        public Rect union(Rect other) {
            return new Rect(Math.min(x1, other.x1), Math.min(z1, other.z1), Math.max(x2, other.x2),
                    Math.max(z2, other.z2));
        }
    }

    /** A part that is only drawn: the body, the cheeks, the keypad plates, the antennas, the stick caps. */
    public record Part(Kind kind, String name, Rect rect) {
    }

    /** The area of one slot: {@code slotRef} as {@link ControlLayout.Slot#ref} names it. */
    public record Zone(String slotRef, Kind kind, Rect rect) {
    }

    /** Extra reach of a zone for the pointer, so one-texel keys are not too small to hit. */
    public static final float HIT_MARGIN = 0.45F;

    private static final Map<TransmitterTier, TransmitterSchematic> ALL = new EnumMap<>(TransmitterTier.class);

    /** Create's Linked Controller: zones {@code up, down, left, right, jump, sneak}. */
    public static final TransmitterSchematic LINKED = linked();
    /**
     * Create: Tweaked Controllers' gamepad: zones {@code button_0..14} (the GLFW gamepad buttons, as the mod numbers
     * them) and {@code axis_0..9} (left +x, -x, +y, -y, right +x, -x, +y, -y, left trigger, right trigger).
     */
    public static final TransmitterSchematic TWEAKED = tweaked();

    private final TransmitterTier tier;
    private final List<Part> parts;
    private final List<Zone> zones;
    private final Rect bounds;
    private final Rect boundsWithoutMasts;

    private TransmitterSchematic(TransmitterTier tier, List<Part> parts, List<Zone> zones) {
        this.tier = tier;
        this.parts = List.copyOf(parts);
        this.zones = List.copyOf(zones);
        Rect all = null;
        Rect withoutMasts = null;
        for (Part part : parts) {
            all = all == null ? part.rect() : all.union(part.rect());
            if (part.kind() != Kind.MAST) {
                withoutMasts = withoutMasts == null ? part.rect() : withoutMasts.union(part.rect());
            }
        }
        for (Zone zone : zones) {
            all = all == null ? zone.rect() : all.union(zone.rect());
            withoutMasts = withoutMasts == null ? zone.rect() : withoutMasts.union(zone.rect());
        }
        this.bounds = all;
        this.boundsWithoutMasts = withoutMasts;
    }

    public static TransmitterSchematic of(TransmitterTier tier) {
        return ALL.get(tier);
    }

    /** How far the choosing screen draws the sticks towards the antennas, in model pixels. */
    private static final float CHOOSER_STICK_LIFT = 1F;
    /** Where the choosing screen moves the T3's lid from its place behind the body: beside it, 1 apart. */
    private static final float CHOOSER_LID_X = 19F;
    private static final float CHOOSER_LID_Z = 12F;

    /**
     * The drawing of the screen that picks a control: the same as {@link #of}, except that on the T2 the sticks sit
     * {@link #CHOOSER_STICK_LIFT} higher than in the model, so that the pad and the face buttons below them stand apart
     * and can be read and clicked, and that the T3's lid lies to the right of the body, as screens are wide, not tall:
     * the drawing gets twice the size.
     */
    public static TransmitterSchematic chooser(TransmitterTier tier) {
        TransmitterSchematic schematic = of(tier);
        if (tier == TransmitterTier.BASIC) {
            return schematic;
        }
        if (tier == TransmitterTier.ADVANCED) {
            return advanced(CHOOSER_LID_X, CHOOSER_LID_Z, false);
        }
        List<Part> parts = schematic.parts.stream()
                .map(part -> part.kind() == Kind.STICK ? new Part(part.kind(), part.name(), lifted(part.rect())) : part)
                .toList();
        List<Zone> zones = schematic.zones.stream()
                .map(zone -> zone.kind() == Kind.STICK_ZONE
                        ? new Zone(zone.slotRef(), zone.kind(), lifted(zone.rect())) : zone)
                .toList();
        return new TransmitterSchematic(tier, parts, zones);
    }

    private static Rect lifted(Rect rect) {
        return new Rect(rect.x1(), rect.z1() - CHOOSER_STICK_LIFT, rect.x2(), rect.z2() - CHOOSER_STICK_LIFT);
    }

    /** The transmitter tier drawn, or {@code null} for {@link #LINKED} and {@link #TWEAKED}. */
    public TransmitterTier tier() {
        return tier;
    }

    /** The drawn parts, back to front. */
    public List<Part> parts() {
        return parts;
    }

    /** The controls, one per slot. */
    public List<Zone> zones() {
        return zones;
    }

    /** Everything drawn, parts and zones. */
    public Rect bounds() {
        return bounds;
    }

    /** Everything but the stowed antenna masts, which only the line art of the HUD draws. */
    public Rect boundsWithoutMasts() {
        return boundsWithoutMasts;
    }

    public Optional<Zone> zone(String slotRef) {
        for (Zone zone : zones) {
            if (zone.slotRef().equals(slotRef)) {
                return Optional.of(zone);
            }
        }
        return Optional.empty();
    }

    /**
     * The slot under a point, in model pixels: a zone that contains it, or else the nearest zone within
     * {@link #HIT_MARGIN}; empty when there is none.
     */
    public Optional<String> slotAt(float x, float z) {
        Zone best = null;
        float bestDistance = Float.MAX_VALUE;
        for (Zone zone : zones) {
            if (zone.rect().contains(x, z)) {
                return Optional.of(zone.slotRef());
            }
            if (zone.rect().grow(HIT_MARGIN).contains(x, z)) {
                float dx = x - zone.rect().centerX();
                float dz = z - zone.rect().centerZ();
                float distance = dx * dx + dz * dz;
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = zone;
                }
            }
        }
        return best == null ? Optional.empty() : Optional.of(best.slotRef());
    }

    /* The tiers, from the cubes of blockbench/transmitter-t1..t3. */

    static {
        ALL.put(TransmitterTier.BASIC, basic());
        ALL.put(TransmitterTier.INTERMEDIATE, intermediate());
        ALL.put(TransmitterTier.ADVANCED, advanced(0F, 0F, true));
    }

    private static Rect r(float x1, float z1, float x2, float z2) {
        return new Rect(x1, z1, x2, z2);
    }

    private static TransmitterSchematic basic() {
        List<Part> parts = new ArrayList<>();
        // The mast folded along the back, its hinge at the right corner (ant_tip, ant_mast, ant_hinge).
        parts.add(new Part(Kind.ANTENNA, "ant_mast", r(2, 2.5F, 15, 4)));
        parts.add(new Part(Kind.BODY, "body", r(2, 4, 14, 12)));
        parts.add(new Part(Kind.CHEEK, "cheek_west", r(1, 5, 2, 11)));
        parts.add(new Part(Kind.CHEEK, "cheek_east", r(14, 5, 15, 11)));
        List<Zone> zones = new ArrayList<>();
        zones.add(new Zone("q", Kind.SWITCH, r(3, 4, 4, 5)));
        zones.add(new Zone("shift", Kind.SWITCH, r(5, 4, 6, 5)));
        zones.add(new Zone("space", Kind.SWITCH, r(10, 4, 11, 5)));
        zones.add(new Zone("e", Kind.SWITCH, r(12, 4, 13, 5)));
        zones.add(new Zone("w", Kind.KEY, r(11, 6, 12, 7)));
        zones.add(new Zone("a", Kind.KEY, r(10, 7, 11, 8)));
        zones.add(new Zone("s", Kind.KEY, r(11, 8, 12, 9)));
        zones.add(new Zone("d", Kind.KEY, r(12, 7, 13, 8)));
        stick(parts, zones, "stick_l", 3, 6, "left", false);
        return new TransmitterSchematic(TransmitterTier.BASIC, parts, zones);
    }

    private static void gamepad(List<Part> parts, List<Zone> zones) {
        parts.add(new Part(Kind.BODY, "body", r(1, 3, 15, 13)));
        parts.add(new Part(Kind.CHEEK, "cheek_west", r(0, 4, 1, 12)));
        parts.add(new Part(Kind.CHEEK, "cheek_east", r(15, 4, 16, 12)));
        zones.add(new Zone("trigger_left+", Kind.TRIGGER, r(2, 2, 5, 3)));
        zones.add(new Zone("trigger_right+", Kind.TRIGGER, r(11, 2, 14, 3)));
        zones.add(new Zone("m1", Kind.SWITCH, r(3, 3, 4, 4)));
        zones.add(new Zone("lb", Kind.SWITCH, r(5, 3, 6, 4)));
        zones.add(new Zone("rb", Kind.SWITCH, r(10, 3, 11, 4)));
        zones.add(new Zone("m2", Kind.SWITCH, r(12, 3, 13, 4)));
        parts.add(new Part(Kind.PAD, "dpad_hub", r(4, 10, 5, 11)));
        zones.add(new Zone("dpad_up", Kind.PAD_ARM, r(4, 9, 5, 10)));
        zones.add(new Zone("dpad_left", Kind.PAD_ARM, r(3, 10, 4, 11)));
        zones.add(new Zone("dpad_down", Kind.PAD_ARM, r(4, 11, 5, 12)));
        zones.add(new Zone("dpad_right", Kind.PAD_ARM, r(5, 10, 6, 11)));
        zones.add(new Zone("face_up", Kind.KEY, r(11, 9, 12, 10)));
        zones.add(new Zone("face_left", Kind.KEY, r(10, 10, 11, 11)));
        zones.add(new Zone("face_down", Kind.KEY, r(11, 11, 12, 12)));
        zones.add(new Zone("face_right", Kind.KEY, r(12, 10, 13, 11)));
        zones.add(new Zone("select", Kind.KEY, r(6, 11, 7, 12)));
        zones.add(new Zone("start", Kind.KEY, r(9, 11, 10, 12)));
        stick(parts, zones, "stick_l", 3, 6, "left", true);
        stick(parts, zones, "stick_r", 10, 6, "right", true);
    }

    private static TransmitterSchematic intermediate() {
        List<Part> parts = new ArrayList<>();
        // The sleeve of the telescopic antenna at the back right corner, its mast stowed behind it.
        parts.add(new Part(Kind.ANTENNA, "ant_sleeve", r(13, 3, 15, 5)));
        mast(parts, "ant", 13.5F);
        List<Zone> zones = new ArrayList<>();
        gamepad(parts, zones);
        return new TransmitterSchematic(TransmitterTier.INTERMEDIATE, sortParts(parts), zones);
    }

    /** The T3 case, open: {@code lidX} and {@code lidZ} move the lid from its place behind the body. */
    private static TransmitterSchematic advanced(float lidX, float lidZ, boolean masts) {
        List<Part> parts = new ArrayList<>();
        List<Zone> zones = new ArrayList<>();
        parts.add(new Part(Kind.BODY, "body", r(-1, 1, 17, 13)));
        // Laid flat behind the body, about the hinge at z 1.
        parts.add(new Part(Kind.KEYPAD_PLATE, "keypad_lid", r(lidX - 1, lidZ - 11, lidX + 17, lidZ + 1)));
        if (masts) {
            // The ends of the open antennas, past the lid.
            for (String side : new String[]{"left", "right"}) {
                float x = side.equals("left") ? 0F : 15F;
                parts.add(new Part(Kind.MAST, "ant_" + side + "_section_3", r(x, -12, x + 1, -11)));
                parts.add(new Part(Kind.MAST, "ant_" + side + "_tip", r(x, -13, x + 1, -12)));
            }
        }
        zones.add(new Zone("trigger_left+", Kind.TRIGGER, r(0, 3, 2, 4)));
        zones.add(new Zone("trigger_right+", Kind.TRIGGER, r(14, 3, 16, 4)));
        zones.add(new Zone("paddle_1", Kind.PADDLE, r(0, 8, 1, 11)));
        zones.add(new Zone("paddle_2", Kind.PADDLE, r(15, 8, 16, 11)));
        String[] switches = {"m1", "lb", "c1", "c2", "rb", "m2"};
        for (int k = 0; k < switches.length; k++) {
            zones.add(new Zone(switches[k], Kind.SWITCH, r(2.5F + 2 * k, 3, 3.5F + 2 * k, 4)));
        }
        parts.add(new Part(Kind.PAD, "dpad_hub", r(3, 10, 4, 11)));
        zones.add(new Zone("dpad_up", Kind.PAD_ARM, r(3, 9, 4, 10)));
        zones.add(new Zone("dpad_left", Kind.PAD_ARM, r(2, 10, 3, 11)));
        zones.add(new Zone("dpad_down", Kind.PAD_ARM, r(3, 11, 4, 12)));
        zones.add(new Zone("dpad_right", Kind.PAD_ARM, r(4, 10, 5, 11)));
        zones.add(new Zone("face_up", Kind.KEY, r(12, 9, 13, 10)));
        zones.add(new Zone("face_left", Kind.KEY, r(11, 10, 12, 11)));
        zones.add(new Zone("face_down", Kind.KEY, r(12, 11, 13, 12)));
        zones.add(new Zone("face_right", Kind.KEY, r(13, 10, 14, 11)));
        // Four joined keys in the middle, a hair apart.
        zones.add(new Zone("fn1", Kind.KEY, r(6, 7, 7.875F, 8.875F)));
        zones.add(new Zone("fn2", Kind.KEY, r(8.125F, 7, 10, 8.875F)));
        zones.add(new Zone("select", Kind.KEY, r(6, 9.125F, 7.875F, 11)));
        zones.add(new Zone("start", Kind.KEY, r(8.125F, 9.125F, 10, 11)));
        stick(parts, zones, "stick_l", 2, 5, "left", true);
        stick(parts, zones, "stick_r", 11, 5, "right", true);
        TransmitterShape.Keypad keypad = TransmitterShape.ADVANCED.keypad();
        float half = keypad.keySize() / 2F;
        for (int key = 1; key <= TransmitterShape.Keypad.ROWS * TransmitterShape.Keypad.COLUMNS; key++) {
            float x = lidX + keypad.key(key)[0];
            float z = lidZ + 2F * keypad.hinge()[2] - keypad.key(key)[2];
            zones.add(new Zone(ControlLayout.keypadId(key), Kind.KEYPAD_KEY, r(x - half, z - half, x + half, z + half)));
        }
        return new TransmitterSchematic(TransmitterTier.ADVANCED, sortParts(parts), zones);
    }

    /** The Linked Controller: a brass box, four keys in a cross on the left, jump and sneak on the right. */
    private static TransmitterSchematic linked() {
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(Kind.ANTENNA, "antenna", r(12, 2, 13, 4)));
        parts.add(new Part(Kind.BODY, "body", r(1, 4, 15, 12)));
        parts.add(new Part(Kind.CHEEK, "cheek_west", r(0, 5, 1, 11)));
        parts.add(new Part(Kind.CHEEK, "cheek_east", r(15, 5, 16, 11)));
        List<Zone> zones = new ArrayList<>();
        zones.add(new Zone("up", Kind.KEY, r(4, 5, 6, 7)));
        zones.add(new Zone("left", Kind.KEY, r(2, 7, 4, 9)));
        zones.add(new Zone("right", Kind.KEY, r(6, 7, 8, 9)));
        zones.add(new Zone("down", Kind.KEY, r(4, 9, 6, 11)));
        zones.add(new Zone("jump", Kind.SWITCH, r(10, 6, 14, 8)));
        zones.add(new Zone("sneak", Kind.SWITCH, r(10, 9, 14, 11)));
        return new TransmitterSchematic(null, sortParts(parts), zones);
    }

    /** The Tweaked Controller: a gamepad, left stick high and right stick low, as the usual pad has them. */
    private static TransmitterSchematic tweaked() {
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(Kind.BODY, "body", r(1, 3, 15, 12)));
        parts.add(new Part(Kind.CHEEK, "grip_west", r(1, 12, 5, 14)));
        parts.add(new Part(Kind.CHEEK, "grip_east", r(11, 12, 15, 14)));
        List<Zone> zones = new ArrayList<>();
        zones.add(new Zone("axis_8", Kind.TRIGGER, r(2, 1, 5, 2)));
        zones.add(new Zone("axis_9", Kind.TRIGGER, r(11, 1, 14, 2)));
        zones.add(new Zone("button_4", Kind.SWITCH, r(2, 2, 5, 3)));
        zones.add(new Zone("button_5", Kind.SWITCH, r(11, 2, 14, 3)));
        zones.add(new Zone("button_6", Kind.KEY, r(6, 5, 7, 6)));
        zones.add(new Zone("button_8", Kind.SWITCH, r(7, 4, 9, 5)));
        zones.add(new Zone("button_7", Kind.KEY, r(9, 5, 10, 6)));
        zones.add(new Zone("button_3", Kind.KEY, r(12, 4, 13, 5)));
        zones.add(new Zone("button_2", Kind.KEY, r(11, 5, 12, 6)));
        zones.add(new Zone("button_1", Kind.KEY, r(13, 5, 14, 6)));
        zones.add(new Zone("button_0", Kind.KEY, r(12, 6, 13, 7)));
        parts.add(new Part(Kind.PAD, "dpad_hub", r(5, 9, 6, 10)));
        zones.add(new Zone("button_11", Kind.PAD_ARM, r(5, 8, 6, 9)));
        zones.add(new Zone("button_14", Kind.PAD_ARM, r(4, 9, 5, 10)));
        zones.add(new Zone("button_12", Kind.PAD_ARM, r(6, 9, 7, 10)));
        zones.add(new Zone("button_13", Kind.PAD_ARM, r(5, 10, 6, 11)));
        // GLFW's y grows downwards: pushing a stick up is its -y.
        stick(parts, zones, "stick_l", 2, 4, "axis_3", "axis_2", "axis_1", "axis_0", "button_9");
        stick(parts, zones, "stick_r", 9, 8, "axis_7", "axis_6", "axis_5", "axis_4", "button_10");
        return new TransmitterSchematic(null, sortParts(parts), zones);
    }

    /**
     * The stowed mast of a telescopic antenna whose sleeve is at the back of the body (z 3): four sections and the tip
     * each show 1 unit when retracted ({@link TransmitterShape.Telescopic#visibleSection}), a column of five cells
     * going back from the sleeve, {@code x} the left edge of the 1-unit-wide mast.
     */
    private static void mast(List<Part> parts, String prefix, float x) {
        for (int k = 0; k < 5; k++) {
            String name = k < 4 ? prefix + "_section_" + (k + 1) : prefix + "_tip";
            parts.add(new Part(Kind.MAST, name, r(x, 2 - k, x + 1, 3 - k)));
        }
    }

    /** The cap of a stick ({@code x}, {@code z} its corner, 3x3) and the zones of its directions and click. */
    private static void stick(List<Part> parts, List<Zone> zones, String part, float x, float z, String side,
                              boolean click) {
        // Up the drawing (towards the antennas) is the stick pushed away from the player: the axis's + direction.
        stick(parts, zones, part, x, z, side + "_y+", side + "_y-", side + "_x-", side + "_x+",
                click ? (side.equals("left") ? "l3" : "r3") : null);
    }

    private static void stick(List<Part> parts, List<Zone> zones, String part, float x, float z, String up,
                              String down, String left, String right, String click) {
        parts.add(new Part(Kind.STICK, part + "_cap", r(x, z, x + 3, z + 3)));
        zones.add(new Zone(up, Kind.STICK_ZONE, r(x + 1, z, x + 2, z + 1)));
        zones.add(new Zone(left, Kind.STICK_ZONE, r(x, z + 1, x + 1, z + 2)));
        zones.add(new Zone(right, Kind.STICK_ZONE, r(x + 2, z + 1, x + 3, z + 2)));
        zones.add(new Zone(down, Kind.STICK_ZONE, r(x + 1, z + 2, x + 2, z + 3)));
        if (click != null) {
            zones.add(new Zone(click, Kind.STICK_ZONE, r(x + 1, z + 1, x + 2, z + 2)));
        }
    }

    /** Antennas and plates behind the body, the body and cheeks, then the stick caps. */
    private static List<Part> sortParts(List<Part> parts) {
        List<Part> sorted = new ArrayList<>(parts);
        Collections.sort(sorted, (a, b) -> Integer.compare(order(a.kind()), order(b.kind())));
        return sorted;
    }

    private static int order(Kind kind) {
        return switch (kind) {
            case ANTENNA, MAST, KEYPAD_PLATE -> 0;
            case BODY, CHEEK -> 1;
            default -> 2;
        };
    }
}
