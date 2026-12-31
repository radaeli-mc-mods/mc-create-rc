package com.radaeli.create_rc.integration.punchy;

import com.radaeli.create_rc.client.FirstPersonArms;
import com.radaeli.create_rc.client.fpv.GogglesArms;
import com.radaeli.create_rc.client.fpv.RemoteView;
import com.radaeli.create_rc.client.transmitter.TransmitterArms;
import com.radaeli.create_rc.fpv.goggles.FpvGogglesItem;
import com.radaeli.create_rc.fpv.goggles.GogglesRig;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.transmitter.TransmitterItem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import punchy.api.PunchyApi;

/**
 * First person with Punchy!, which draws the hands itself and does not look at the hand events: without this, its arms
 * and items show together with ours while the transmitter or the goggles move, and over the FPV view.
 *
 * <p>Punchy! keeps the arms: it draws them, with their skin, sleeve and armor, where our animations put them
 * ({@link FirstPersonArms#pose}), coming from its own pose and going back to it. We still draw the transmitter and the
 * strap. Everything goes through the public {@code PunchyApi}, whose third version (Punchy! 3.2, the oldest one
 * {@code neoforge.mods.toml} accepts) has these calls. The held items' poses are data: {@code assets/punchy/compat/create_rc.json}
 * and {@code assets/create_rc/punchy_rules}.
 *
 * <p>Referenced only when the mod is installed ({@code Integrations.punchy()}).
 */
public final class PunchyHands {
    private static final String ID = CreateRcMod.MOD_ID;
    /** Without a question from Punchy! for this long, it is not drawing that arm (or its player turned us off). */
    private static final long ASKED_MILLIS = 250L;

    /** What we know of one arm of the local player. */
    private static final class Arm {
        private final boolean right;
        private long askedAt = Long.MIN_VALUE / 2;
        private boolean busy;
        /** What the hand held in the last pass. */
        private Item held = Items.AIR;
        /** Whether Punchy! was showing this arm when its task began, so it has a pose to come from. */
        private boolean shown;
        private long posedAt = Long.MIN_VALUE;
        @Nullable
        private FirstPersonArms.Pose pose;

        private Arm(boolean right) {
            this.right = right;
        }

        /** Our pose, worked out once a millisecond however often Punchy! asks (it gives each callback a small budget). */
        @Nullable
        private FirstPersonArms.Pose pose() {
            long now = Util.getMillis();
            if (now != posedAt) {
                posedAt = now;
                pose = FirstPersonArms.pose(right);
            }
            return pose;
        }

        private boolean drawn() {
            return Util.getMillis() - askedAt < ASKED_MILLIS;
        }
    }

    private static final Arm RIGHT = new Arm(true);
    private static final Arm LEFT = new Arm(false);
    /** The palm in the space of Punchy!'s arm matrices, as {@code GogglesRig.ARM_LENGTH} in blocks. */
    private static final Vector3f PALM = new Vector3f(0F, -GogglesRig.ARM_LENGTH / 16F, 0F);
    /** Punchy!'s right arm at rest with an item, in camera space, as measured by blockbench/punchy-held-poses.mjs. */
    private static final Matrix4f REST = new Matrix4f(
            0.9826F, -0.1491F, -0.1111F, 0F, 0.0836F, -0.1793F, 0.9802F, 0F,
            -0.1660F, -0.9724F, -0.1637F, 0F, 0.6875F, -0.7188F, -0.4436F, 1F);
    private static final Matrix4f MIRROR = new Matrix4f().scaling(-1F, 1F, 1F);
    private static final Matrix4f SCRATCH = new Matrix4f();

    private PunchyHands() {
    }

    public static void register() {
        PunchyApi.onFrame(ID, "start", (partialTick, pass) -> {
            begin(RIGHT);
            begin(LEFT);
        });
        PunchyApi.externalArmPose(ID, (player, leftArm, partialTick, out) -> pose(leftArm ? LEFT : RIGHT, out));
        PunchyApi.claimArm(ID, (player, leftArm) -> busy(!leftArm));
        PunchyApi.hideLayers(ID, (player, leftArm) -> hidesItem(!leftArm) ? PunchyApi.LAYER_ITEM : 0);
        PunchyApi.offArmVisibility(ID, player -> offArmBusy() ? Boolean.TRUE : null);
        PunchyApi.hideHands(ID, RemoteView::isRendering);
        PunchyApi.onMoment(ID, "", moment -> {
            // Our animation follows at once, so Punchy!'s clip for the use key would only jolt the item on its way.
            if (moment.name().equals("use") && moment.hand() != PunchyApi.NO_HAND && moment.cancelable()
                    && putOn(moment.hand() == PunchyApi.MAIN_HAND)) {
                moment.cancel();
            }
        });
        FirstPersonArms.setDrawer(new FirstPersonArms.Drawer() {
            @Override
            public boolean draws(boolean right) {
                return (right ? RIGHT : LEFT).drawn();
            }

            @Override
            public boolean holdsItems() {
                return RIGHT.drawn() || LEFT.drawn();
            }
        });
    }

    /** Before Punchy! draws: notes whether an arm that starts a task was on screen in the pass before. */
    private static void begin(Arm arm) {
        boolean busy = arm.pose() != null;
        if (busy && !arm.busy) {
            arm.shown = PunchyApi.armMatrix(!arm.right, SCRATCH);
        }
        arm.busy = busy;
        LocalPlayer player = Minecraft.getInstance().player;
        arm.held = player == null ? Items.AIR : player.getItemInHand(hand(player, arm.right)).getItem();
    }

    private static InteractionHand hand(LocalPlayer player, boolean right) {
        return right == (player.getMainArm() == HumanoidArm.RIGHT) ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
    }

    /** Whether the hand is putting the transmitter or the goggles on, or the one it had in the last pass just left it, to be worn. */
    private static boolean putOn(boolean mainHand) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        boolean right = mainHand == (player.getMainArm() == HumanoidArm.RIGHT);
        if (TransmitterArms.equipsFrom(right) || GogglesArms.takesFrom(player, right)) {
            return true;
        }
        Item held = (mainHand == (player.getMainArm() == HumanoidArm.RIGHT) ? RIGHT : LEFT).held;
        return (held instanceof TransmitterItem || held instanceof FpvGogglesItem)
                && !player.getItemInHand(mainHand ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND).is(held);
    }

    /** Fills in where our animation puts the arm and answers how far Punchy!'s own arm goes there. */
    private static float pose(Arm arm, Matrix4f out) {
        arm.askedAt = Util.getMillis();
        FirstPersonArms.Pose pose = arm.pose();
        if (pose == null) {
            return 0F;
        }
        if (pose.carried() != null) {
            return carry(arm, pose, out);
        }
        if (arm.shown) {
            FirstPersonArms.armToView(pose, 1F, out);
            return Math.min(1F, pose.reach());
        }
        // An arm that was not on screen comes in from outside it, as ours does.
        FirstPersonArms.armToView(pose, pose.reach(), out);
        return 1F;
    }

    /**
     * The hand that takes the held transmitter to the chest: Punchy!'s own blend would turn the arm about a shoulder on
     * the move and let go of it on the way, so the arm is blended here with the palm kept on the item. It starts from
     * the arm at rest rather than from {@code out}: the item left the hand, so Punchy!'s own arm is already dropping.
     */
    private static float carry(Arm arm, FirstPersonArms.Pose pose, Matrix4f out) {
        Matrix4f rest = FirstPersonArms.handToView(new Matrix4f())
                .mul(arm.right ? REST : new Matrix4f(MIRROR).mul(REST).mul(MIRROR));
        Matrix4f there = FirstPersonArms.armToView(pose, 1F, new Matrix4f());
        float amount = Math.min(1F, pose.reach());
        Vector3f palm = rest.transformPosition(new Vector3f(PALM)).add(FirstPersonArms.directionToView(pose.carried()))
                .lerp(there.transformPosition(new Vector3f(PALM)), amount);
        Quaternionf turn = rest.getUnnormalizedRotation(new Quaternionf())
                .slerp(there.getUnnormalizedRotation(new Quaternionf()), amount);
        float scale = rest.getScale(new Vector3f()).lerp(there.getScale(new Vector3f()), amount).x;
        out.rotation(turn).scale(scale);
        out.setTranslation(palm.sub(out.transformDirection(new Vector3f(PALM))));
        return 1F;
    }

    private static boolean busy(boolean right) {
        return (right ? RIGHT : LEFT).pose() != null || TransmitterArms.equipsFrom(right);
    }

    /** The item of a busy hand is put away, as in third person; the transmitter being put on is drawn by us. */
    private static boolean hidesItem(boolean right) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        HumanoidArm arm = right ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
        return TransmitterArms.equipsFrom(right) || TransmitterArms.busy(player, arm) || GogglesArms.busy(player, arm);
    }

    private static boolean offArmBusy() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && (player.getMainArm() == HumanoidArm.LEFT ? RIGHT : LEFT).pose() != null;
    }
}
