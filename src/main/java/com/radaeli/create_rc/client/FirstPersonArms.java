package com.radaeli.create_rc.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.client.fpv.GogglesArms;
import com.radaeli.create_rc.client.transmitter.TransmitterArms;
import com.radaeli.create_rc.fpv.goggles.GogglesRig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The local player's arms in first person while they handle the transmitter or the goggles: where each one goes this
 * frame ({@link #pose}) and who draws it. We draw them as plain player arms, unless a mod with first-person arms of its
 * own (Punchy!, {@code integration/punchy}) takes a pose and draws its arm there instead ({@link Drawer}).
 */
public final class FirstPersonArms {
    /** Below this reach an arm is left alone. */
    public static final float MIN_REACH = 0.001F;

    /** Another mod that may draw the arms in our place. */
    public interface Drawer {
        /** Whether it draws the player's {@code right} or left arm at our pose in the current frame. */
        boolean draws(boolean right);

        /** Whether it shows the hands' items in its own hands, placed as {@code TransmitterRig.viewInPunchyHand} and
         * {@code GogglesHold.viewInPunchyHand} say. */
        boolean holdsItems();
    }

    private static final Drawer NOBODY = new Drawer() {
        @Override
        public boolean draws(boolean right) {
            return false;
        }

        @Override
        public boolean holdsItems() {
            return false;
        }
    };

    private static Drawer drawer = NOBODY;
    /** From the space the hands are drawn in to the camera's, in the last hand pass: vanilla's bob and hand sway. */
    private static final Matrix4f HAND_TO_VIEW = new Matrix4f();

    private static final Matrix4f ARM = new Matrix4f();

    /**
     * An arm on its way to a task.
     *
     * @param shoulder the arm's pivot, in the goggles rig's root space
     * @param xRot     the arm's full turn at the task, reached at {@code reach} 1; at 0 it hangs, out of view
     * @param reach    how far the arm left its own pose for the task, 0 to 1
     * @param carried  while the hand takes an item along that another mod's hand held, how far its grip is from where
     *                 that hand holds items at rest, in camera space; {@code null} otherwise
     */
    public record Pose(float[] shoulder, float xRot, float yRot, float reach, @Nullable float[] carried) {
        public Pose(float[] shoulder, float xRot, float yRot, float reach) {
            this(shoulder, xRot, yRot, reach, null);
        }
    }

    private FirstPersonArms() {
    }

    public static void setDrawer(Drawer other) {
        drawer = other;
    }

    public static Drawer drawer() {
        return drawer;
    }

    /** Where the local player's {@code right} or left arm goes this frame, or {@code null} while it has no task. */
    @Nullable
    public static Pose pose(boolean right) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return null;
        }
        Pose pose = TransmitterArms.inView() ? TransmitterArms.viewPose(player, right) : GogglesArms.viewPose(player, right);
        return pose == null || pose.reach() <= MIN_REACH && pose.carried() == null ? null : pose;
    }

    /** The width of the window over its height. */
    public static float aspect() {
        Minecraft minecraft = Minecraft.getInstance();
        return (float) minecraft.getWindow().getWidth() / Math.max(1, minecraft.getWindow().getHeight());
    }

    /** Called for every hand event: keeps the pass's own motion, so an arm drawn elsewhere can follow it. */
    public static void capture(RenderHandEvent event) {
        HAND_TO_VIEW.set(RenderSystem.getModelViewMatrix()).mul(event.getPoseStack().last().pose());
    }

    /**
     * Arm space to camera space for a turn of the arm, in blocks. In arm space the shoulder is the origin and the arm
     * hangs along -y, x to the right and z towards the viewer.
     */
    public static Matrix4f armToView(Pose pose, float amount, Matrix4f out) {
        return out.set(HAND_TO_VIEW)
                .mul(ARM.set(GogglesRig.armToView(pose.shoulder(), pose.xRot() * amount, pose.yRot() * amount)));
    }

    /** From the space the hands are drawn in to the camera's. */
    public static Matrix4f handToView(Matrix4f out) {
        return out.set(HAND_TO_VIEW);
    }

    /** A direction of the space the hands are drawn in, in camera space. */
    public static Vector3f directionToView(float[] direction) {
        return HAND_TO_VIEW.transformDirection(new Vector3f(direction));
    }

    /** Root space to camera space, fixed to the camera like vanilla hands (GogglesRig.rootToView). */
    public static void rootToCamera(PoseStack poseStack) {
        poseStack.scale(0.9375F, 0.9375F, 0.9375F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180F));
        poseStack.translate(0F, -GogglesRig.EYE_Y / 16F, 0F);
    }

    /** Draws the arm of {@code pose} at its reach, unless another mod draws it. */
    public static void draw(RenderHandEvent event, LocalPlayer player, boolean right, Pose pose) {
        if (drawer.draws(right)) {
            return;
        }
        EntityRenderer<? super LocalPlayer> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        if (!(renderer instanceof PlayerRenderer playerRenderer)) {
            return;
        }
        PlayerModel<AbstractClientPlayer> model = playerRenderer.getModel();
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        PartPose armPose = arm.storePose();
        PartPose sleevePose = sleeve.storePose();
        boolean armVisible = arm.visible;
        boolean sleeveVisible = sleeve.visible;
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();
        try {
            // Hanging at the shoulder, then raised by the reach: the arm comes in from below the side edge.
            arm.setPos(pose.shoulder()[0], pose.shoulder()[1], pose.shoulder()[2]);
            arm.setRotation(pose.xRot() * pose.reach(), pose.yRot() * pose.reach(), 0F);
            arm.visible = true;
            sleeve.copyFrom(arm);
            sleeve.visible = player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
            poseStack.pushPose();
            rootToCamera(poseStack);
            ResourceLocation skin = player.getSkin().texture();
            arm.render(poseStack, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
            sleeve.render(poseStack, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        } finally {
            arm.loadPose(armPose);
            sleeve.loadPose(sleevePose);
            arm.visible = armVisible;
            sleeve.visible = sleeveVisible;
        }
    }
}
