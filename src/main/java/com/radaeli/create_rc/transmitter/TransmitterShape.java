package com.radaeli.create_rc.transmitter;

import java.util.ArrayList;
import java.util.List;

/**
 * What differs between the transmitter tiers on the player (DESIGN-CONTROLE.md): the part models and how each moves
 * (sticks, antennas, keypad), the strap's lugs, where the hands take the transmitter and where it is held. Everything
 * else (the shared placements, the strap, the arms' ways) is in {@link TransmitterRig}. All points are in model space (y
 * up, the antenna end towards -z, the edge facing the player at high z). Pure: no Minecraft classes.
 *
 * <p>Each hand has four places on the transmitter: where it carries the item before it is put on
 * ({@link #handGrip}: the side, or the T3 case's handle); its side, where the equipping hand holds it at the chest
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
     * A telescopic antenna (T2, T3): sections that come out of the body along -z, then the tip. Each part is modelled
     * fully out. Retracted, the first {@code stowedSections} show 1 unit each and the others are inside them, out of
     * sight: all four on the T2's rod, only the widest on the T3, whose sections narrow away from the case.
     */
    public record Telescopic(String prefix, float x, float y, float baseZ, int sections, float sectionLength,
                             int stowedSections) implements Antenna {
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
            return new float[]{x, y, baseZ - visible(sections, extension) - 0.5F};
        }

        /** How much of a section (0 is the one next to the body) shows: 1 or nothing retracted, all of it out. */
        public float visibleSection(int section, float extension) {
            float e = Math.max(0F, Math.min(1F, extension));
            float stowed = section < stowedSections ? 1F : 0F;
            return stowed + (sectionLength - stowed) * e;
        }

        /** How much the first {@code count} sections show together. */
        private float visible(int count, float extension) {
            float length = 0F;
            for (int k = 0; k < count; k++) {
                length += visibleSection(k, extension);
            }
            return length;
        }

        /**
         * How a section (0 is the one next to the body) is drawn: its model, modelled out at full length, is moved
         * so its front face sits at {@code front} and squeezed along z to the length that shows.
         *
         * @return {front of the drawn section, front of the modelled section, z scale}, the scale 0 while it is inside
         */
        public float[] sectionTransform(int section, float extension) {
            return new float[]{baseZ - visible(section + 1, extension), baseZ - (section + 1) * sectionLength,
                    visibleSection(section, extension) / sectionLength};
        }

        /** How far the tip moves along z from where it is modelled (fully out). */
        public float tipShift(float extension) {
            return sections * sectionLength - visible(sections, extension);
        }

        /** The length out, from the back face to the end of the tip. */
        public float length(float extension) {
            return visible(sections, extension) + 1F;
        }
    }

    /**
     * A folding mast (T1): one part, modelled folded along the back, swung about an upright hinge by
     * {@code openDegrees} to point away from the player, as the other tiers' antennas do. The hand takes it
     * {@code grabFromHinge} along it, half way, where a first-person arm still reaches it all along. It may swing a little past open before it settles.
     */
    public record Folding(String part, float[] hinge, float[] folded, float openDegrees, float grabFromHinge)
            implements Antenna {
        @Override
        public List<String> parts() {
            return List.of(part);
        }

        /** How far past open the mast may give, as a share of its swing. */
        public static final float GIVE = 0.1F;

        /** The mast's turn about the hinge, in degrees about y. */
        public float angle(float extension) {
            return openDegrees * Math.max(0F, Math.min(1F + GIVE, extension));
        }

        @Override
        public float[] grab(float extension) {
            return swing(folded, extension);
        }

        /** A point of the folded mast where the swing has taken it. */
        public float[] swing(float[] point, float extension) {
            float[] v = TransmitterRig.rotateY(new float[]{point[0] - hinge[0], point[1] - hinge[1], point[2] - hinge[2]},
                    (float) Math.toRadians(angle(extension)));
            return new float[]{hinge[0] + v[0], hinge[1] + v[1], hinge[2] + v[2]};
        }
    }

    /**
     * The keypad (T3): the lining of the case's lid, modelled closed, its keys facing down. The lid swings about a
     * hinge on the x axis, at the back of the case, and stands up facing the player. The keys are a part of their own,
     * drawn only while the lid is open.
     *
     * @param hinge       a point of the hinge
     * @param openDegrees the open lid's turn about x
     * @param firstKey    the centre of key 1, on its face; the others follow {@code pitch} apart, to the right and, in
     *                    rows, towards the hinge
     * @param latch       where the hand takes the closed lid to swing it
     */
    public record Keypad(String part, String keys, float[] hinge, float openDegrees, float[] firstKey, float pitch,
                         float keySize, float[] latch) {
        public static final int COLUMNS = 8;
        public static final int ROWS = 5;

        /** The lid's turn about the hinge, in degrees about x, for an opening from 0 (closed) to 1 (open). */
        public float angle(float open) {
            return openDegrees * Math.max(0F, Math.min(1F, open));
        }

        /** The middle of key {@code key} (1 to 40, row by row), on its face, with the lid closed. */
        public float[] key(int key) {
            int index = key - 1;
            return new float[]{firstKey[0] + index % COLUMNS * pitch, firstKey[1], firstKey[2] - index / COLUMNS * pitch};
        }

        /** Where the hand has the latch, for an opening. */
        public float[] grab(float open) {
            return swing(latch, open);
        }

        /** A point of the closed lid where the swing has taken it. */
        public float[] swing(float[] point, float open) {
            float[] v = TransmitterRig.rotateX(new float[]{point[0] - hinge[0], point[1] - hinge[1], point[2] - hinge[2]},
                    (float) Math.toRadians(angle(open)));
            return new float[]{hinge[0] + v[0], hinge[1] + v[1], hinge[2] + v[2]};
        }
    }

    /**
     * The button on the T3's lid that opens the case: a part of its own, modelled out, that sinks into the lid.
     *
     * @param top    the middle of its top, out
     * @param over   where the hand comes from, a little over it
     * @param off    where it goes afterwards, beside the case
     */
    public record Button(String part, float[] top, float[] over, float[] off) {
        /** How far the hand rises above the straight way to {@code off}, so that it lifts off instead of rubbing. */
        private static final float LIFT = 2.5F;

        /** The hand that presses it, from over it (0) to on it (1), {@code depth} pixels in, and off it (2). */
        public float[] palm(float reach, float depth) {
            float[] on = {top[0], top[1] - Math.max(0F, depth), top[2]};
            if (reach <= 1F) {
                return TransmitterRig.lerp(over, on, reach);
            }
            float away = reach - 1F;
            float[] palm = TransmitterRig.lerp(on, off, away);
            palm[1] += LIFT * 4F * away * (1F - away);
            return palm;
        }
    }

    /**
     * How the hand carries the item before it is put on: where it takes it, and the item's turn in the hand, in third
     * person and in first person ({@link TransmitterRig.Placement} angles, for the right hand; mirrored for the left).
     *
     * @param palm   third person: how far behind a held item's origin, which vanilla puts at the front of the hand, the
     *               grip is, in pixels; 2 is the middle of the hand
     * @param viewAt where the grip is on the screen, in camera space
     */
    public record InHand(float[] grip, float pitch, float yaw, float roll, float palm, float[] viewAt, float viewPitch,
                         float viewYaw, float viewRoll) {
    }

    private final List<Stick> sticks;
    private final Antenna rightAntenna;
    private final Antenna leftAntenna;
    private final Keypad keypad;
    private final Button button;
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
    private final InHand inHand;
    private final float[] strapVia;
    private final TransmitterRig.Placement hanging;
    private final TransmitterRig.Placement raised;
    private final TransmitterRig.Placement viewRaised;
    private final TransmitterRig.Placement near;
    private final TransmitterRig.Placement viewNear;

    private TransmitterShape(Builder b) {
        this.sticks = List.copyOf(b.sticks);
        this.rightAntenna = b.rightAntenna;
        this.leftAntenna = b.leftAntenna;
        this.keypad = b.keypad;
        this.button = b.button;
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
        this.inHand = b.inHand;
        this.strapVia = b.strapVia;
        this.hanging = b.hanging;
        this.raised = b.raised;
        this.viewRaised = b.viewRaised;
        this.near = b.near == null ? b.raised : b.near;
        this.viewNear = b.viewNear == null ? b.viewRaised : b.viewNear;
    }

    /* The tiers. */

    private static final float[][] T2_LUG = {{0F, 2.3F, 3F}, {1F, 3.9F, 4F}};
    private static final float[][] T2_RING = {{-0.7F, 2.6F, 3.15F}, {0F, 3.6F, 3.85F}};
    private static final float[] T2_HOOK = {-0.35F, 3.1F, 3.5F};

    /**
     * T1: a 12 wide body between copper cheeks, one stick on the left and the d-pad on the right, and a copper mast
     * hinged at the back right corner, folded to the left along the back, pointing away when open. The lugs sit in the
     * notch between the body (from z 4) and the cheek (from z 5).
     */
    public static final TransmitterShape BASIC = new Builder()
            .stick(new Stick("stick_l", new float[]{4.5F, 4F, 7.5F}, 0))
            .rightAntenna(new Folding("ant_mast", new float[]{14F, 3F, 3F}, new float[]{9F, 3F, 3F}, -90F, 5F))
            .lug(new float[][]{{1F, 2.3F, 4F}, {2F, 3.9F, 5F}}, new float[][]{{0.3F, 2.6F, 4.15F}, {1F, 3.6F, 4.85F}},
                    new float[]{0.65F, 3.1F, 4.5F})
            .grips(new float[]{1.5F, 3F, 9.5F}, 0, new float[]{14.5F, 3F, 9.5F}, -1)
            .sides(new float[]{0.5F, 2F, 8F}, new float[]{15.5F, 2F, 8F})
            .build();

    /** T2: two sticks under the thumbs, one telescopic antenna at the back right corner. */
    public static final TransmitterShape INTERMEDIATE = new Builder()
            .stick(new Stick("stick_l", new float[]{4.5F, 4F, 7.5F}, 0))
            .stick(new Stick("stick_r", new float[]{11.5F, 4F, 7.5F}, 1))
            .rightAntenna(new Telescopic("ant_", 14F, 5F, 3F, 4, 6F, 4))
            .lug(T2_LUG, T2_RING, T2_HOOK)
            .grips(new float[]{1F, 3F, 9F}, 0, new float[]{15F, 3F, 9F}, 1)
            .sides(new float[]{-0.5F, 2F, 8F}, new float[]{16.5F, 2F, 8F})
            .build();

    /**
     * T3: a field case, 18 wide and 12 deep: a shallow base with the controls, a deep lid lined with the keypad, an
     * antenna of three narrowing sections at each back corner and a handle between them. Closed, nothing but the case
     * shows. The left hand holds it from below, held close, while the right one strikes the button and swings the lid by
     * its latch; then both go to the sticks. In use it is held flatter and lower than the other tiers, so the lid faces the eyes and stays under the
     * middle of the view.
     */
    public static final TransmitterShape ADVANCED = new Builder()
            .stick(new Stick("stick_l", new float[]{3.5F, 4F, 6.5F}, 0))
            .stick(new Stick("stick_r", new float[]{12.5F, 4F, 6.5F}, 1))
            .rightAntenna(new Telescopic("ant_right_", 15.5F, 3F, 1F, 3, 8F, 1))
            .leftAntenna(new Telescopic("ant_left_", 0.5F, 3F, 1F, 3, 8F, 1))
            .keypad(new Keypad("keypad", "keypad_keys", new float[]{8F, 5F, 1F}, -105F, new float[]{1F, 7F, 11F}, 2F,
                    1.5F, new float[]{8F, 5.5F, 13.5F}))
            .lug(new float[][]{{-1.4F, 2.3F, 2F}, {-1F, 3.9F, 3F}}, new float[][]{{-2.1F, 2.6F, 2.15F}, {-1.4F, 3.6F, 2.85F}},
                    new float[]{-1.75F, 3.1F, 2.5F})
            .strapVia(new float[]{-2F, 9.6F, 7F})
            .grips(new float[]{-0.5F, 3F, 8F}, 0, new float[]{16.5F, 3F, 8F}, 1)
            .button(new Button("keypad_button", new float[]{8F, 11F, 7F}, new float[]{9.5F, 16.5F, 6.5F},
                    new float[]{18.5F, 11.5F, 12F}))
            .holds(new float[]{4F, 2F, 9F}, new float[]{13.5F, 2F, 13.5F})
            .sides(new float[]{-1F, 3.5F, 8F}, new float[]{17F, 3.5F, 8F})
            .inHand(new InHand(new float[]{8F, 3.5F, -0.5F}, 90F, 90F, 0F, 2F,
                    new float[]{0.48F, -0.21F, -0.83F}, 95F, -58F, 0F))
            .placed(new TransmitterRig.Placement(0F, -6.9F, -7.2F, -8F, 0F, 0F),
                    new TransmitterRig.Placement(0F, -5.6F, -7.2F, 20F, 0F, 0F),
                    new TransmitterRig.Placement(0F, -0.48F, -1F, 22F, 0F, 0F))
            .near(new TransmitterRig.Placement(0F, -6.2F, -6.8F, 14F, 0F, 0F),
                    new TransmitterRig.Placement(0F, -0.33F, -0.66F, 36F, 0F, 0F))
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
        if (keypad != null) {
            parts.add(keypad.part());
            parts.add(keypad.keys());
        }
        if (button != null) {
            parts.add(button.part());
        }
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

    /** The keypad in the lid (T3), or {@code null}. */
    public Keypad keypad() {
        return keypad;
    }

    /** The button on the lid (T3), or {@code null}. */
    public Button button() {
        return button;
    }

    public boolean hasKeypad() {
        return keypad != null;
    }

    /* Where it is. */

    /** Hanging from the neck, in rig space. */
    public TransmitterRig.Placement hanging() {
        return hanging;
    }

    /** Held up in use, in rig space. */
    public TransmitterRig.Placement raised() {
        return raised;
    }

    /** Held up in use in first person, in camera space. */
    public TransmitterRig.Placement viewRaised() {
        return viewRaised;
    }

    /** Held up, in rig space: in use (0), or close to the body for the hands to work on the closed case (1). */
    public TransmitterRig.Placement raised(float close) {
        return raised.lerp(near, close);
    }

    /** As {@link #raised(float)}, in first person, in camera space. */
    public TransmitterRig.Placement viewRaised(float close) {
        return viewRaised.lerp(viewNear, close);
    }

    /* The strap's lugs. */

    /** Where the strap's snap hook takes the lug's ring at the {@code right} rear corner. */
    public float[] hook(boolean right) {
        return right ? mirror(leftHook) : leftHook.clone();
    }

    /**
     * Where the strap goes round the {@code right} edge of the closed case, on its way from the hook to the chest, or
     * {@code null} when nothing is in its way.
     */
    public float[] strapVia(boolean right) {
        return strapVia == null ? null : right ? mirror(strapVia) : strapVia.clone();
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

    /** How the hand carries the item before it is put on, or {@code null}: by its side. */
    public InHand inHand() {
        return inHand;
    }

    /** Where the hand holds the item before it is put on. */
    public float[] handGrip(boolean right) {
        return inHand == null ? sideGrip(right) : right ? inHand.grip().clone() : mirror(inHand.grip());
    }

    /** Third person: how far behind a held item's origin the hand holds it, in pixels ({@link InHand#palm}). */
    public float palm() {
        return inHand == null ? 0F : inHand.palm();
    }

    /**
     * Where the equipping hand holds the transmitter while it brings it to the chest: from where it carried the item
     * (0) to the side (1).
     */
    public float[] carryGrip(boolean right, float toChest) {
        return TransmitterRig.lerp(handGrip(right), sideGrip(right), Math.max(0F, Math.min(1F, toChest)));
    }

    private static float[] mirror(float[] model) {
        return new float[]{16F - model[0], model[1], model[2]};
    }

    private static final class Builder {
        private final List<Stick> sticks = new ArrayList<>();
        private Keypad keypad;
        private Button button;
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
        private InHand inHand;
        private float[] strapVia;
        private TransmitterRig.Placement hanging = TransmitterRig.HANG;
        private TransmitterRig.Placement raised = TransmitterRig.HOLD;
        private TransmitterRig.Placement viewRaised = TransmitterRig.VIEW_HOLD;
        private TransmitterRig.Placement near;
        private TransmitterRig.Placement viewNear;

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

        Builder keypad(Keypad keypad) {
            this.keypad = keypad;
            return this;
        }

        Builder button(Button button) {
            this.button = button;
            return this;
        }

        Builder near(TransmitterRig.Placement near, TransmitterRig.Placement viewNear) {
            this.near = near;
            this.viewNear = viewNear;
            return this;
        }

        Builder inHand(InHand inHand) {
            this.inHand = inHand;
            return this;
        }

        Builder strapVia(float[] left) {
            strapVia = left;
            return this;
        }

        Builder placed(TransmitterRig.Placement hanging, TransmitterRig.Placement raised, TransmitterRig.Placement viewRaised) {
            this.hanging = hanging;
            this.raised = raised;
            this.viewRaised = viewRaised;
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
