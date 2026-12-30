package com.radaeli.create_rc.transmitter;

import com.radaeli.create_rc.transmitter.TransmitterSchematic.Kind;
import com.radaeli.create_rc.transmitter.TransmitterSchematic.Part;
import com.radaeli.create_rc.transmitter.TransmitterSchematic.Rect;
import com.radaeli.create_rc.transmitter.TransmitterSchematic.Zone;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * A {@link TransmitterSchematic} as line art, for the FPV HUD (A4.3): the strokes that draw the controller as outlines
 * only. The chassis is one silhouette (the body and its cheeks, or grips, merged, so the line follows the shape and
 * not the boxes it is made of), the directional pad is one cross, a stick is a rounded cap with a stem that moves, and each
 * control is its own outline, rounded for the keys that are round and square for the rest. Pure: no Minecraft classes.
 *
 * <p>A stroke is a list of straight segments in the model pixels of the schematic, along the grid or at 45 degrees
 * (the chamfer of a rounded corner). {@link Stroke#slotRef} says which control it is: a stroke of a control is drawn in
 * the highlight colour while that control is held, and in the line colour while idle only when {@link Stroke#idle}.
 */
public final class SchematicOutline {
    /** One straight segment, from ({@code x1}, {@code z1}) to ({@code x2}, {@code z2}). */
    public record Seg(float x1, float z1, float x2, float z2) {
        public boolean diagonal() {
            return x1 != x2 && z1 != z2;
        }
    }

    /**
     * One outline. {@code slotRef} is the control it stands for, {@code null} for a part that is only drawn; {@code idle}
     * whether it is drawn while the control is not held (the arms of a pad are not: the pad's cross already shows where
     * they are). {@code stick} is set on a stick's stem, which moves inside the cap with the stick's axes.
     */
    public record Stroke(String slotRef, boolean idle, List<Seg> segments, Stick stick) {
        public Stroke(String slotRef, boolean idle, List<Seg> segments) {
            this(slotRef, idle, segments, null);
        }
    }

    /** The slots that move a stick's stem, and the one its click presses ({@code null} without a click). */
    public record Stick(String up, String down, String left, String right, String click) {
        /** How far the stem goes at full deflection, in model pixels: up to the inside of the cap's line. */
        public static final float TRAVEL = 0.85F;

        /**
         * How far the stem is from the centre, {x, z} in model pixels, with each direction held by {@code held} (0 to 1).
         * The way is a circle, as the cap is.
         */
        public float[] offset(ToFloatFunction held) {
            float x = held.of(right) - held.of(left);
            float z = held.of(down) - held.of(up);
            float length = Math.max(1F, (float) Math.hypot(x, z));
            return new float[]{x / length * TRAVEL, z / length * TRAVEL};
        }
    }

    /** How far the control of a slot is held, 0 to 1. */
    @FunctionalInterface
    public interface ToFloatFunction {
        float of(String slotRef);
    }

    /** How much a round key's corners are cut, in model pixels. */
    public static final float KEY_CUT = 0.3F;
    /** How much a stick cap's corners are cut, in model pixels. */
    public static final float CAP_CUT = 0.7F;

    private SchematicOutline() {
    }

    /** The parts and controls as the line art places them: {@link #spread} applied to a schematic. */
    public record Layout(List<Part> parts, List<Zone> zones) {
    }

    /** How far the pad and the face buttons are moved from their stick, and the sticks from them, in model pixels. */
    public static final float SPREAD = 0.5F;

    /**
     * The schematic with its crowded controls moved apart for clarity (the line art, not the cubes of the model, whose
     * positions the schematic keeps): on the T2 the sticks go up and the directional pad and the face
     * buttons go down by {@link #SPREAD}, so each pad stops touching the stick above it, and select and start go
     * apart so that they stop touching the pad and the face buttons beside them. Everything else stays.
     */
    public static Layout spread(TransmitterSchematic schematic) {
        boolean gamepad = schematic.tier() == TransmitterTier.INTERMEDIATE;
        List<Rect> caps = new ArrayList<>();
        for (Part part : schematic.parts()) {
            if (part.kind() == Kind.STICK) {
                caps.add(part.rect());
            }
        }
        List<Part> parts = new ArrayList<>();
        for (Part part : schematic.parts()) {
            float dz = !gamepad ? 0F : part.kind() == Kind.STICK ? -SPREAD : part.kind() == Kind.PAD ? SPREAD : 0F;
            parts.add(dz == 0F ? part : new Part(part.kind(), part.name(), move(part.rect(), 0F, dz)));
        }
        List<Zone> zones = new ArrayList<>();
        for (Zone zone : schematic.zones()) {
            float dx = 0F;
            float dz = 0F;
            if (gamepad) {
                String ref = zone.slotRef();
                if (zone.kind() == Kind.PAD_ARM || ref.startsWith("face_")) {
                    dz = SPREAD;
                } else if (zone.kind() == Kind.STICK_ZONE) {
                    dz = -SPREAD;
                } else if (ref.equals("select")) {
                    dx = SPREAD;
                } else if (ref.equals("start")) {
                    dx = -SPREAD;
                }
            }
            zones.add(dx == 0F && dz == 0F ? zone : new Zone(zone.slotRef(), zone.kind(), move(zone.rect(), dx, dz)));
        }
        return new Layout(parts, zones);
    }

    private static Rect move(Rect r, float dx, float dz) {
        return new Rect(r.x1() + dx, r.z1() + dz, r.x2() + dx, r.z2() + dz);
    }

    /**
     * The strokes of {@code schematic}, laid out by {@link #spread}: the parts first, then the controls. The antennas
     * and their sleeves are behind the chassis, the triggers and the paddles: what they hide is not drawn
     * ({@link #hide}), so only what comes out from behind is.
     */
    public static List<Stroke> of(TransmitterSchematic schematic) {
        Layout layout = spread(schematic);
        List<Stroke> strokes = new ArrayList<>();
        List<Rect> chassis = new ArrayList<>();
        List<Rect> pad = new ArrayList<>();
        List<Rect> antennas = new ArrayList<>();
        for (Part part : layout.parts()) {
            switch (part.kind()) {
                case BODY, CHEEK -> chassis.add(part.rect());
                case PAD -> pad.add(part.rect());
                case ANTENNA, MAST -> antennas.add(part.rect());
                case STICK -> {
                    Rect cap = part.rect();
                    strokes.add(new Stroke(null, true, rounded(cap, CAP_CUT)));
                    Rect stem = new Rect(cap.x1() + 1, cap.z1() + 1, cap.x2() - 1, cap.z2() - 1);
                    strokes.add(new Stroke(null, true, rounded(stem, KEY_CUT), stickOf(cap, layout.zones())));
                }
                default -> strokes.add(new Stroke(null, true, rounded(part.rect(), 0F)));
            }
        }
        // What is in front of the antennas: the chassis, and the triggers and paddles on its back edge.
        List<Rect> inFront = new ArrayList<>(chassis);
        for (Zone zone : layout.zones()) {
            if (zone.kind() == Kind.TRIGGER || zone.kind() == Kind.PADDLE) {
                inFront.add(zone.rect());
            }
        }
        for (Rect antenna : antennas) {
            strokes.add(new Stroke(null, true, hide(rounded(antenna, 0F), inFront)));
        }
        // The chassis goes first so that everything else is drawn over it.
        strokes.add(0, new Stroke(null, true, union(chassis)));
        for (Zone zone : layout.zones()) {
            if (zone.kind() == Kind.PAD_ARM) {
                pad.add(zone.rect());
            }
        }
        if (!pad.isEmpty()) {
            strokes.add(new Stroke(null, true, union(pad)));
        }
        for (Zone zone : layout.zones()) {
            Rect rect = zone.rect();
            if (zone.kind() == Kind.STICK_ZONE) {
                // The stem shows it, by where it is.
                continue;
            }
            strokes.add(switch (zone.kind()) {
                case PAD_ARM -> new Stroke(zone.slotRef(), false, rounded(rect, 0F));
                case KEY -> new Stroke(zone.slotRef(), true, rounded(rect, KEY_CUT));
                default -> new Stroke(zone.slotRef(), true, rounded(rect, 0F));
            });
        }
        return strokes;
    }

    /** The stick whose cap is {@code cap}, from where its zones are on it. */
    private static Stick stickOf(Rect cap, List<Zone> zones) {
        String[] refs = new String[5];
        for (Zone zone : zones) {
            float x = zone.rect().centerX() - cap.centerX();
            float z = zone.rect().centerZ() - cap.centerZ();
            if (zone.kind() == Kind.STICK_ZONE && cap.contains(zone.rect().centerX(), zone.rect().centerZ())) {
                refs[z < -0.5F ? 0 : z > 0.5F ? 1 : x < -0.5F ? 2 : x > 0.5F ? 3 : 4] = zone.slotRef();
            }
        }
        return new Stick(refs[0], refs[1], refs[2], refs[3], refs[4]);
    }

    /**
     * What is left of {@code segments} once what lies in {@code covers}, closed rectangles in front of them, is taken
     * away: a straight segment loses the parts of it inside a cover, the lines on a cover's own edge included (the
     * cover draws those). Diagonal segments are kept.
     */
    public static List<Seg> hide(List<Seg> segments, List<Rect> covers) {
        List<Seg> out = new ArrayList<>();
        for (Seg seg : segments) {
            if (seg.diagonal()) {
                out.add(seg);
                continue;
            }
            boolean horizontal = seg.z1() == seg.z2();
            float from = horizontal ? Math.min(seg.x1(), seg.x2()) : Math.min(seg.z1(), seg.z2());
            float to = horizontal ? Math.max(seg.x1(), seg.x2()) : Math.max(seg.z1(), seg.z2());
            float line = horizontal ? seg.z1() : seg.x1();
            // The covered stretches of the segment, in order.
            List<float[]> hidden = new ArrayList<>();
            for (Rect cover : covers) {
                float lo = horizontal ? cover.z1() : cover.x1();
                float hi = horizontal ? cover.z2() : cover.x2();
                if (line < lo || line > hi) {
                    continue;
                }
                float a = Math.max(from, horizontal ? cover.x1() : cover.z1());
                float b = Math.min(to, horizontal ? cover.x2() : cover.z2());
                if (a < b) {
                    hidden.add(new float[]{a, b});
                }
            }
            hidden.sort((p, q) -> Float.compare(p[0], q[0]));
            float cursor = from;
            for (float[] stretch : hidden) {
                if (stretch[0] > cursor) {
                    out.add(piece(horizontal, line, cursor, stretch[0]));
                }
                cursor = Math.max(cursor, stretch[1]);
            }
            if (cursor < to) {
                out.add(piece(horizontal, line, cursor, to));
            }
        }
        return out;
    }

    private static Seg piece(boolean horizontal, float line, float from, float to) {
        return horizontal ? new Seg(from, line, to, line) : new Seg(line, from, line, to);
    }

    /** The outline of a rectangle, its corners cut by {@code cut} (0 for square ones). */
    public static List<Seg> rounded(Rect r, float cut) {
        float c = Math.min(cut, Math.min(r.width(), r.height()) / 2F - 0.01F);
        List<Seg> out = new ArrayList<>();
        if (c <= 0F) {
            out.add(new Seg(r.x1(), r.z1(), r.x2(), r.z1()));
            out.add(new Seg(r.x2(), r.z1(), r.x2(), r.z2()));
            out.add(new Seg(r.x2(), r.z2(), r.x1(), r.z2()));
            out.add(new Seg(r.x1(), r.z2(), r.x1(), r.z1()));
            return out;
        }
        out.add(new Seg(r.x1() + c, r.z1(), r.x2() - c, r.z1()));
        out.add(new Seg(r.x2() - c, r.z1(), r.x2(), r.z1() + c));
        out.add(new Seg(r.x2(), r.z1() + c, r.x2(), r.z2() - c));
        out.add(new Seg(r.x2(), r.z2() - c, r.x2() - c, r.z2()));
        out.add(new Seg(r.x2() - c, r.z2(), r.x1() + c, r.z2()));
        out.add(new Seg(r.x1() + c, r.z2(), r.x1(), r.z2() - c));
        out.add(new Seg(r.x1(), r.z2() - c, r.x1(), r.z1() + c));
        out.add(new Seg(r.x1(), r.z1() + c, r.x1() + c, r.z1()));
        return out;
    }

    /**
     * The outline of the union of rectangles that touch along edges without overlapping (a body and its cheeks, the
     * arms and hub of a pad): every half pixel of every edge is toggled, so the edges two rectangles share cancel,
     * and what is left is joined into the longest straight segments. Coordinates must be multiples of 0.5.
     */
    public static List<Seg> union(List<Rect> rects) {
        Set<Edge> edges = new HashSet<>();
        for (Rect r : rects) {
            int x1 = half(r.x1());
            int x2 = half(r.x2());
            int z1 = half(r.z1());
            int z2 = half(r.z2());
            for (int x = x1; x < x2; x++) {
                toggle(edges, new Edge(true, z1, x));
                toggle(edges, new Edge(true, z2, x));
            }
            for (int z = z1; z < z2; z++) {
                toggle(edges, new Edge(false, x1, z));
                toggle(edges, new Edge(false, x2, z));
            }
        }
        // Group the half pixels that are left by the line they lie on, then join the ones that follow each other.
        Map<List<Integer>, List<Integer>> lines = new TreeMap<>((a, b) -> a.get(0) != b.get(0)
                ? Integer.compare(a.get(0), b.get(0)) : Integer.compare(a.get(1), b.get(1)));
        for (Edge edge : edges) {
            lines.computeIfAbsent(List.of(edge.horizontal() ? 0 : 1, edge.fixed()), k -> new ArrayList<>())
                    .add(edge.start());
        }
        List<Seg> out = new ArrayList<>();
        for (Map.Entry<List<Integer>, List<Integer>> line : lines.entrySet()) {
            boolean horizontal = line.getKey().get(0) == 0;
            float fixed = line.getKey().get(1) / 2F;
            List<Integer> starts = line.getValue();
            starts.sort(null);
            int from = starts.get(0);
            int last = from;
            for (int i = 1; i <= starts.size(); i++) {
                if (i < starts.size() && starts.get(i) == last + 1) {
                    last = starts.get(i);
                    continue;
                }
                out.add(horizontal ? new Seg(from / 2F, fixed, (last + 1) / 2F, fixed)
                        : new Seg(fixed, from / 2F, fixed, (last + 1) / 2F));
                if (i < starts.size()) {
                    from = starts.get(i);
                    last = from;
                }
            }
        }
        return out;
    }

    /** One half pixel of a grid line: {@code fixed} the line's coordinate, {@code start} where the half pixel begins. */
    private record Edge(boolean horizontal, int fixed, int start) {
    }

    /** Receives the filled rectangles a stroke is made of, in pixels: {@code x1 < x2}, {@code y1 < y2}. */
    public interface Sink {
        void fill(int x1, int y1, int x2, int y2);
    }

    /**
     * Draws {@code seg} as filled rectangles: a line {@code thickness} pixels thick (even) centred on the segment,
     * {@code scale} pixels to a model pixel, with the schematic's {@code bounds} corner at ({@code margin},
     * {@code margin}). Straight segments are lengthened by half the thickness at both ends so the corners they make
     * close; a diagonal one is a row of squares.
     */
    public static void raster(Seg seg, Rect bounds, int margin, int scale, int thickness, Sink sink) {
        int h = thickness / 2;
        int x1 = margin + Math.round((seg.x1() - bounds.x1()) * scale);
        int y1 = margin + Math.round((seg.z1() - bounds.z1()) * scale);
        int x2 = margin + Math.round((seg.x2() - bounds.x1()) * scale);
        int y2 = margin + Math.round((seg.z2() - bounds.z1()) * scale);
        if (x1 == x2 || y1 == y2) {
            sink.fill(Math.min(x1, x2) - h, Math.min(y1, y2) - h, Math.max(x1, x2) + h, Math.max(y1, y2) + h);
            return;
        }
        int steps = Math.max(Math.abs(x2 - x1), Math.abs(y2 - y1));
        for (int i = 0; i <= steps; i++) {
            int x = x1 + Math.round((x2 - x1) * (float) i / steps);
            int y = y1 + Math.round((y2 - y1) * (float) i / steps);
            sink.fill(x - h, y - h, x + h, y + h);
        }
    }

    private static int half(float v) {
        float h = v * 2F;
        if (Math.abs(h - Math.round(h)) > 1e-4F) {
            throw new IllegalArgumentException("not on the half pixel grid: " + v);
        }
        return Math.round(h);
    }

    private static void toggle(Set<Edge> edges, Edge edge) {
        if (!edges.remove(edge)) {
            edges.add(edge);
        }
    }
}
