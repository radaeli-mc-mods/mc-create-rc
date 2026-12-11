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
 * is the stick's click on the tiers that have one. The T3 keypad is drawn open, its two halves beside the body, each
 * key one texel. Every slot of a tier has exactly one zone (TransmitterSchematicTest), so the choosing screen can offer
 * them all and a HUD can light any of them. Pure: no Minecraft classes.
 */
public final class TransmitterSchematic {
    /** What a drawn part is, for its look; zones are always controls. */
    public enum Kind { BODY, CHEEK, KEYPAD_PLATE, ANTENNA, STICK, KEY, SWITCH, TRIGGER, PADDLE, KEYPAD_KEY, STICK_ZONE }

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

    private final TransmitterTier tier;
    private final List<Part> parts;
    private final List<Zone> zones;
    private final Rect bounds;

    private TransmitterSchematic(TransmitterTier tier, List<Part> parts, List<Zone> zones) {
        this.tier = tier;
        this.parts = List.copyOf(parts);
        this.zones = List.copyOf(zones);
        Rect all = null;
        for (Part part : parts) {
            all = all == null ? part.rect() : all.union(part.rect());
        }
        for (Zone zone : zones) {
            all = all == null ? zone.rect() : all.union(zone.rect());
        }
        this.bounds = all;
    }

    public static TransmitterSchematic of(TransmitterTier tier) {
        return ALL.get(tier);
    }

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
        ALL.put(TransmitterTier.ADVANCED, advanced());
    }

    private static Rect r(float x1, float z1, float x2, float z2) {
        return new Rect(x1, z1, x2, z2);
    }

    private static TransmitterSchematic basic() {
        List<Part> parts = new ArrayList<>();
        // The mast folded along the back, its hinge at the right corner (ant_tip, ant_mast, ant_hinge).
        parts.add(new Part(Kind.ANTENNA, "ant_mast", r(2, 3, 15, 4)));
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

    /** The T2 body, shared by the T3. */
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
        zones.add(new Zone("dpad_up", Kind.KEY, r(4, 9, 5, 10)));
        zones.add(new Zone("dpad_left", Kind.KEY, r(3, 10, 4, 11)));
        zones.add(new Zone("dpad_down", Kind.KEY, r(4, 11, 5, 12)));
        zones.add(new Zone("dpad_right", Kind.KEY, r(5, 10, 6, 11)));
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
        // The sleeve of the telescopic antenna at the back right corner.
        parts.add(new Part(Kind.ANTENNA, "ant_sleeve", r(13, 3, 15, 5)));
        List<Zone> zones = new ArrayList<>();
        gamepad(parts, zones);
        return new TransmitterSchematic(TransmitterTier.INTERMEDIATE, sortParts(parts), zones);
    }

    private static TransmitterSchematic advanced() {
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(Kind.ANTENNA, "ant_left_sleeve", r(1, 3, 3, 5)));
        parts.add(new Part(Kind.ANTENNA, "ant_right_sleeve", r(13, 3, 15, 5)));
        parts.add(new Part(Kind.KEYPAD_PLATE, "keypad_left_plate", r(-8, 3, 0, 13)));
        parts.add(new Part(Kind.KEYPAD_PLATE, "keypad_right_plate", r(16, 3, 24, 13)));
        List<Zone> zones = new ArrayList<>();
        gamepad(parts, zones);
        zones.add(new Zone("c1", Kind.SWITCH, r(7, 3, 8, 4)));
        zones.add(new Zone("c2", Kind.SWITCH, r(8, 3, 9, 4)));
        zones.add(new Zone("paddle_1", Kind.PADDLE, r(6, 2, 7, 3)));
        zones.add(new Zone("paddle_2", Kind.PADDLE, r(9, 2, 10, 3)));
        zones.add(new Zone("fn1", Kind.KEY, r(7, 9, 8, 10)));
        zones.add(new Zone("fn2", Kind.KEY, r(8, 9, 9, 10)));
        // Keys 1 texel wide with a dark texel between: columns 0, 2, 4, 6 from the outer edge, rows 2 apart from z 4.
        // Key N is row * 8 + column + 1, columns 1 to 4 on the left half and 5 to 8 on the right.
        for (int row = 0; row < 5; row++) {
            for (int column = 0; column < 8; column++) {
                float x = column < 4 ? -7.5F + column * 2F : 16.5F + (column - 4) * 2F;
                float z = 4F + row * 2F;
                zones.add(new Zone(ControlLayout.keypadId(row * 8 + column + 1), Kind.KEYPAD_KEY,
                        r(x, z, x + 1F, z + 1F)));
            }
        }
        return new TransmitterSchematic(TransmitterTier.ADVANCED, sortParts(parts), zones);
    }

    /** The cap of a stick ({@code x}, {@code z} its corner, 3x3) and the zones of its directions and click. */
    private static void stick(List<Part> parts, List<Zone> zones, String part, float x, float z, String side,
                              boolean click) {
        parts.add(new Part(Kind.STICK, part + "_cap", r(x, z, x + 3, z + 3)));
        String horizontal = side + "_x";
        String vertical = side + "_y";
        // Up the drawing (towards the antennas) is the stick pushed away from the player: the axis's + direction.
        zones.add(new Zone(vertical + "+", Kind.STICK_ZONE, r(x + 1, z, x + 2, z + 1)));
        zones.add(new Zone(horizontal + "-", Kind.STICK_ZONE, r(x, z + 1, x + 1, z + 2)));
        zones.add(new Zone(horizontal + "+", Kind.STICK_ZONE, r(x + 2, z + 1, x + 3, z + 2)));
        zones.add(new Zone(vertical + "-", Kind.STICK_ZONE, r(x + 1, z + 2, x + 2, z + 3)));
        if (click) {
            zones.add(new Zone(side.equals("left") ? "l3" : "r3", Kind.STICK_ZONE, r(x + 1, z + 1, x + 2, z + 2)));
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
            case ANTENNA, KEYPAD_PLATE -> 0;
            case BODY, CHEEK -> 1;
            default -> 2;
        };
    }
}
