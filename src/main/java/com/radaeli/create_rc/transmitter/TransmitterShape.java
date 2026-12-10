package com.radaeli.create_rc.transmitter;

import java.util.ArrayList;
import java.util.List;

/**
 * What differs between the transmitter tiers on the player (DESIGN-CONTROLE.md): the part models and how each moves
 * (sticks, antennas, keypad), the strap's lugs, and where the hands take the transmitter. Everything else (placements,
 * the strap, the arms' ways) is shared, in {@link TransmitterRig}. All points are in model space (y up, the antenna end
 * towards -z, the edge facing the player at high z). Pure: no Minecraft classes.
 *
 * <p>Each hand has three places on the transmitter: its side, where the equipping hand carries it
 * ({@link #sideGrip}); its hold, where it takes the transmitter to raise it and holds it while the other hand works
 * ({@link #hold}); and its grip in use, the piloting position ({@link #grip}), where the thumb rides a stick when there
 * is one under it.
 */
public final class TransmitterShape {
    /** A stick: its part model, the base of its stem it tilts about, and which input drives it (0 left, 1 right). */
    public record Stick(String part, float[] pivot, int input) {
    }

    /** An antenna the right (or, on the left, the left) hand opens; {@code extension} 0 is stowed, 1 out. */
    public sealed interface Antenna permits Telescopic, Folding {
        /** The part models it is drawn from. */
        List<String> parts();

        /** Where the hand takes it to pull or fold it, for an extension. */
        float[] grab(float extension);
    }

    /**
     * A telescopic antenna (T2, T3): a sleeve on the body (part of {@code body}), sections that come out of its back
     * face along -z, then the tip. Each part is modelled fully out; retracted, each section shows 1 unit.
     */
    public record Telescopic(String prefix, float x, float y, float baseZ, int sections, float sectionLength)
            implements Antenna {
        @Override
        public List<String> parts() {
            List<String> parts = new ArrayList<>();
            for (int k = 1; k <= sections; k++) {
                parts.add(prefix + "section_" + k);
            }
            parts.add(prefix + "tip");
            return parts;
        }

        /** The tip's centre. */
        @Override
        public float[] grab(float extension) {
            return new float[]{x, y, baseZ - sections * visibleSection(extension) - 0.5F};
        }

        /** How much of each section shows: 1 when retracted, the whole section when out. */
        public float visibleSection(float extension) {
            float e = Math.max(0F, Math.min(1F, extension));
            return 1F + (sectionLength - 1F) * e;
        }

        /**
         * How a section (0 is the one next to the sleeve) is drawn: its model, modelled out at full length, is moved
         * so its front face sits at {@code front} and squeezed along z to the length that shows.
         *
         * @return {front of the drawn section, front of the modelled section, z scale}
         */
        public float[] sectionTransform(int section, float extension) {
            float visible = visibleSection(extension);
            return new float[]{baseZ - (section + 1) * visible, baseZ - (section + 1) * sectionLength,
                    visible / sectionLength};
        }

        /** How far the tip moves along z from where it is modelled (fully out). */
        public float tipShift(float extension) {
            return sections * (sectionLength - visibleSection(extension));
        }

        /** The length out, from the sleeve's back face to the end of the tip. */
        public float length(float extension) {
            return sections * visibleSection(extension) + 1F;
        }
    }

    /**
     * A folding mast (T1): one part, modelled folded along the back, swung about a hinge on the z axis by
     * {@code openDegrees} to stand up. The hand takes it {@code grabFromHinge} along it, near the tip.
     */
    public record Folding(String part, float[] hinge, float[] folded, float openDegrees, float grabFromHinge)
            implements Antenna {
        @Override
        public List<String> parts() {
            return List.of(part);
        }

        /** The mast's turn about the hinge, in degrees about z. */
        public float angle(float extension) {
            return openDegrees * Math.max(0F, Math.min(1F, extension));
        }

        @Override
        public float[] grab(float extension) {
            return swing(folded, extension);
        }

        /** A point of the folded mast where the swing has taken it. */
        public float[] swing(float[] point, float extension) {
            float[] v = TransmitterRig.rotateZ(new float[]{point[0] - hinge[0], point[1] - hinge[1], point[2] - hinge[2]},
                    (float) Math.toRadians(angle(extension)));
            return new float[]{hinge[0] + v[0], hinge[1] + v[1], hinge[2] + v[2]};
        }
    }

    /**
     * One half of a folding keypad (T3): modelled open, beside the body; closed it turns {@code closedDegrees} about
     * the hinge (on the z axis, at the foot of a cheek) and lies under the body, keys down.
     */
    public record KeypadHalf(String part, float[] hinge, float closedDegrees) {
        /** The half's turn about the hinge, in degrees about z, for an opening from 0 (closed) to 1 (open). */
        public float angle(float open) {
            return closedDegrees * (1F - Math.max(0F, Math.min(1F, open)));
        }
    }

    private final List<Stick> sticks;
    private final Antenna rightAntenna;
    private final Antenna leftAntenna;
    private final List<KeypadHalf> keypad;
    private final float[][] leftLug;
    private final float[][] leftRing;
    private final float[] leftHook;
    private final float[] leftGrip;
    private final float[] rightGrip;
    private final int leftThumb;
    private final int rightThumb;
    private final float[] leftHold;
    private final float[] rightHold;
    private final float[] leftSide;
    private final float[] rightSide;

    private TransmitterShape(Builder b) {
        this.sticks = List.copyOf(b.sticks);
        this.rightAntenna = b.rightAntenna;
        this.leftAntenna = b.leftAntenna;
        this.keypad = List.copyOf(b.keypad);
        this.leftLug = b.leftLug;
        this.leftRing = b.leftRing;
        this.leftHook = b.leftHook;
        this.leftGrip = b.leftGrip;
        this.rightGrip = b.rightGrip;
        this.leftThumb = b.leftThumb;
        this.rightThumb = b.rightThumb;
        this.leftHold = b.leftHold == null ? b.leftGrip : b.leftHold;
        this.rightHold = b.rightHold == null ? b.rightGrip : b.rightHold;
        this.leftSide = b.leftSide;
        this.rightSide = b.rightSide;
    }

    /* The tiers. */

    private static final float[][] T2_LUG = {{0F, 2.3F, 3F}, {1F, 3.9F, 4F}};
    private static final float[][] T2_RING = {{-0.7F, 2.6F, 3.15F}, {0F, 3.6F, 3.85F}};
    private static final float[] T2_HOOK = {-0.35F, 3.1F, 3.5F};

    /**
     * T1: a 12 wide body between copper cheeks, one stick on the left and the d-pad on the right, and a copper mast
     * hinged at the back right corner, folded to the left along the back, standing up when open. The lugs sit in the
     * notch between the body (from z 4) and the cheek (from z 5).
     */
    public static final TransmitterShape BASIC = new Builder()
            .stick(new Stick("stick_l", new float[]{4.5F, 4F, 7.5F}, 0))
            .rightAntenna(new Folding("ant_mast", new float[]{14F, 3F, 3.5F}, new float[]{4F, 3F, 3.5F}, -90F, 10F))
            .lug(new float[][]{{1F, 2.3F, 4F}, {2F, 3.9F, 5F}}, new float[][]{{0.3F, 2.6F, 4.15F}, {1F, 3.6F, 4.85F}},
                    new float[]{0.65F, 3.1F, 4.5F})
            .grips(new float[]{1.5F, 3F, 9.5F}, 0, new float[]{14.5F, 3F, 9.5F}, -1)
            .sides(new float[]{0.5F, 2F, 8F}, new float[]{15.5F, 2F, 8F})
            .build();

    /** T2: two sticks under the thumbs, one telescopic antenna at the back right corner. */
    public static final TransmitterShape INTERMEDIATE = new Builder()
            .stick(new Stick("stick_l", new float[]{4.5F, 4F, 7.5F}, 0))
            .stick(new Stick("stick_r", new float[]{11.5F, 4F, 7.5F}, 1))
            .rightAntenna(new Telescopic("ant_", 14F, 5F, 3F, 4, 6F))
            .lug(T2_LUG, T2_RING, T2_HOOK)
            .grips(new float[]{1F, 3F, 9F}, 0, new float[]{15F, 3F, 9F}, 1)
            .sides(new float[]{-0.5F, 2F, 8F}, new float[]{16.5F, 2F, 8F})
            .build();

    /**
     * T3: the T2 body, an antenna at each back corner and the keypad in two halves hinged under the cheeks. The keypad
     * open takes the cheeks' sides, so the hands hold the transmitter by the near edge, clear of it, until it is open,
     * and only then go to the sticks.
     */
    public static final TransmitterShape ADVANCED = new Builder()
            .stick(new Stick("stick_l", new float[]{4.5F, 4F, 7.5F}, 0))
            .stick(new Stick("stick_r", new float[]{11.5F, 4F, 7.5F}, 1))
            .rightAntenna(new Telescopic("ant_right_", 14F, 5F, 3F, 4, 6F))
            .leftAntenna(new Telescopic("ant_left_", 2F, 5F, 3F, 4, 6F))
            .keypad(new KeypadHalf("keypad_left", new float[]{0F, 0F, 8F}, 180F))
            .keypad(new KeypadHalf("keypad_right", new float[]{16F, 0F, 8F}, -180F))
            .lug(T2_LUG, T2_RING, T2_HOOK)
            .grips(new float[]{1F, 3F, 9F}, 0, new float[]{15F, 3F, 9F}, 1)
            .holds(new float[]{3.5F, 2F, 13.5F}, new float[]{12.5F, 2F, 13.5F})
            .sides(new float[]{-0.5F, 2F, 8F}, new float[]{16.5F, 2F, 8F})
            .build();

    /* Parts. */

    /** Every part model, {@code body} first. */
    public List<String> parts() {
        List<String> parts = new ArrayList<>();
        parts.add("body");
        sticks.forEach(stick -> parts.add(stick.part()));
        if (rightAntenna != null) {
            parts.addAll(rightAntenna.parts());
        }
        if (leftAntenna != null) {
            parts.addAll(leftAntenna.parts());
        }
        keypad.forEach(half -> parts.add(half.part()));
        return parts;
    }

    public List<Stick> sticks() {
        return sticks;
    }

    /** The antenna the right hand opens, or {@code null}. */
    public Antenna rightAntenna() {
        return rightAntenna;
    }

    /** The antenna the left hand opens (T3), or {@code null}. */
    public Antenna leftAntenna() {
        return leftAntenna;
    }

    public Antenna antenna(boolean right) {
        return right ? rightAntenna : leftAntenna;
    }

    public List<KeypadHalf> keypad() {
        return keypad;
    }

    public boolean hasKeypad() {
        return !keypad.isEmpty();
    }

    /* The strap's lugs. */

    /** Where the strap's snap hook takes the lug's ring at the {@code right} rear corner. */
    public float[] hook(boolean right) {
        return right ? mirror(leftHook) : leftHook.clone();
    }

    /** The boxes of the lug at the {@code right} rear corner, {from, to} each: the lug, its ring. */
    public float[][][] lug(boolean right) {
        float[][][] boxes = {leftLug, leftRing};
        float[][][] out = new float[boxes.length][][];
        for (int i = 0; i < boxes.length; i++) {
            float[] from = boxes[i][0];
            float[] to = boxes[i][1];
            out[i] = right ? new float[][]{{16F - to[0], from[1], from[2]}, {16F - from[0], to[1], to[2]}}
                    : new float[][]{from.clone(), to.clone()};
        }
        return out;
    }

    /* Hands. */

    /**
     * Where a hand holds the transmitter in use, following the stick under its thumb, if any.
     *
     * @param sticks left x, left y, right x, right y, each -1 to 1 (x to the right, y forward)
     */
    public float[] grip(boolean right, float[] sticks) {
        float[] base = right ? rightGrip : leftGrip;
        int thumb = right ? rightThumb : leftThumb;
        if (thumb < 0) {
            return base.clone();
        }
        float x = sticks[thumb * 2];
        float y = sticks[thumb * 2 + 1];
        return new float[]{base[0] + x * TransmitterRig.THUMB_TRAVEL, base[1], base[2] - y * TransmitterRig.THUMB_TRAVEL};
    }

    /** Where a hand takes the transmitter to raise it, and holds it while the other hand works. */
    public float[] hold(boolean right) {
        return (right ? rightHold : leftHold).clone();
    }

    /** Where the equipping hand holds the transmitter, by its side. */
    public float[] sideGrip(boolean right) {
        return (right ? rightSide : leftSide).clone();
    }

    private static float[] mirror(float[] model) {
        return new float[]{16F - model[0], model[1], model[2]};
    }

    private static final class Builder {
        private final List<Stick> sticks = new ArrayList<>();
        private final List<KeypadHalf> keypad = new ArrayList<>();
        private Antenna rightAntenna;
        private Antenna leftAntenna;
        private float[][] leftLug;
        private float[][] leftRing;
        private float[] leftHook;
        private float[] leftGrip;
        private float[] rightGrip;
        private int leftThumb;
        private int rightThumb;
        private float[] leftHold;
        private float[] rightHold;
        private float[] leftSide;
        private float[] rightSide;

        Builder stick(Stick stick) {
            sticks.add(stick);
            return this;
        }

        Builder rightAntenna(Antenna antenna) {
            rightAntenna = antenna;
            return this;
        }

        Builder leftAntenna(Antenna antenna) {
            leftAntenna = antenna;
            return this;
        }

        Builder keypad(KeypadHalf half) {
            keypad.add(half);
            return this;
        }

        Builder lug(float[][] lug, float[][] ring, float[] hook) {
            leftLug = lug;
            leftRing = ring;
            leftHook = hook;
            return this;
        }

        Builder grips(float[] left, int leftStick, float[] right, int rightStick) {
            leftGrip = left;
            leftThumb = leftStick;
            rightGrip = right;
            rightThumb = rightStick;
            return this;
        }

        Builder holds(float[] left, float[] right) {
            leftHold = left;
            rightHold = right;
            return this;
        }

        Builder sides(float[] left, float[] right) {
            leftSide = left;
            rightSide = right;
            return this;
        }

        TransmitterShape build() {
            return new TransmitterShape(this);
        }
    }
}
