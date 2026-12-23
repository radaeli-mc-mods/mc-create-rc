package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.goggles.GogglesMotion;
import com.radaeli.create_rc.fpv.goggles.GogglesRig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/**
 * The free arm while it handles the goggles.
 *
 * <ul>
 *     <li>Third person, seen by everyone: after the model's own animation, the arm is turned towards the point where
 *     the hand holds the optic, which follows the head and the hinge ({@link GogglesRig#reachInThirdPerson}). The
 *     motion's reach blends the arm's own pose into that one, so it leaves and comes back smoothly.</li>
 *     <li>First person: the same arm, at its real place under the camera, reaches past the top of the screen for
 *     the goggles, then rides the lower edge of the screen the goggles bring down
 *     ({@link GogglesRig#reachInFirstPerson}). Whatever that hand held is hidden while it is busy.</li>
 * </ul>
 */
public final class GogglesArms {
    /** Below this reach the arm is left alone. */
    private static final float MIN_REACH = 0.001F;

    private GogglesArms() {
    }

    /** Whether {@code player}'s {@code arm} is busy with the goggles, so whatever it holds is hidden. */
    public static boolean busy(LivingEntity entity, HumanoidArm arm) {
        return entity instanceof AbstractClientPlayer player && arm == GogglesPoses.reachingArm(player)
                && GogglesPoses.frame(player.getUUID()).reach() > 0.05F;
    }

    /* Third person. */

    /** Called after {@link HumanoidModel#setupAnim}; poses the reaching arm of a player. */
    public static void poseThirdPerson(HumanoidModel<?> model, LivingEntity entity, float ageInTicks) {
        // Vanilla poses the first-person arm through setupAnim with zeroed arguments; that arm is left alone.
        if (ageInTicks == 0F || !(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        GogglesMotion.Frame frame = GogglesPoses.frame(player.getUUID());
        if (frame.reach() <= MIN_REACH) {
            return;
        }
        boolean right = GogglesPoses.reachingArm(player) == HumanoidArm.RIGHT;
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart head = model.head;
        float[] angles = GogglesRig.reachInThirdPerson(GogglesLook.of(FpvGoggles.wornVisibly(player)).fit(),
                frame.hinge(), right,
                new float[]{head.zRot, head.yRot, head.xRot}, new float[]{head.x, head.y, head.z},
                new float[]{arm.x, arm.y, arm.z});
        blend(arm, angles, frame.reach());
    }

    private static void blend(ModelPart arm, float[] angles, float reach) {
        arm.xRot = lerp(arm.xRot, angles[0], reach);
        arm.yRot = lerp(arm.yRot, angles[1], reach);
        arm.zRot = lerp(arm.zRot, 0F, reach);
    }

    private static float lerp(float from, float to, float amount) {
        return from + (to - from) * amount;
    }

    /* First person. */

    /** Draws the arm handling the goggles in the hand of {@code event}, if it is that hand. */
    static void renderFirstPerson(RenderHandEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || event.getHand() != InteractionHand.OFF_HAND) {
            return;
        }
        GogglesMotion.Frame frame = GogglesPoses.ownMovingFrame();
        if (frame == null || frame.reach() <= MIN_REACH) {
            return;
        }
        event.setCanceled(true);
        if (player.isInvisible()) {
            return;
        }
        EntityRenderer<? super LocalPlayer> renderer = minecraft.getEntityRenderDispatcher().getRenderer(player);
        if (!(renderer instanceof PlayerRenderer playerRenderer)) {
            return;
        }
        boolean right = GogglesPoses.reachingArm(player) == HumanoidArm.RIGHT;
        float aspect = (float) minecraft.getWindow().getWidth() / Math.max(1, minecraft.getWindow().getHeight());
        float[] angles = GogglesRig.reachInFirstPerson(right, GogglesRig.palmScreenX(right),
                GogglesRig.palmScreenY(frame.curtain()), aspect);
        float[] shoulder = GogglesRig.firstPersonShoulder(right);

        PlayerModel<AbstractClientPlayer> model = playerRenderer.getModel();
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        PartPose armPose = arm.storePose();
        PartPose sleevePose = sleeve.storePose();
        boolean armVisible = arm.visible;
        boolean sleeveVisible = sleeve.visible;
        try {
            // Hanging at the shoulder, then raised by the reach: the arm comes in from below the side edge.
            arm.setPos(shoulder[0], shoulder[1], shoulder[2]);
            arm.setRotation(0F, 0F, 0F);
            blend(arm, angles, frame.reach());
            arm.visible = true;
            sleeve.copyFrom(arm);
            sleeve.visible = player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);

            PoseStack poseStack = event.getPoseStack();
            poseStack.pushPose();
            // Root space to camera space, fixed to the camera like vanilla hands (GogglesRig.rootToView).
            poseStack.scale(0.9375F, 0.9375F, 0.9375F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(180F));
            poseStack.translate(0F, -GogglesRig.EYE_Y / 16F, 0F);
            ResourceLocation skin = player.getSkin().texture();
            MultiBufferSource buffers = event.getMultiBufferSource();
            int light = event.getPackedLight();
            arm.render(poseStack, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
            sleeve.render(poseStack, buffers.getBuffer(RenderType.entityTranslucent(skin)), light,
                    OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        } finally {
            arm.loadPose(armPose);
            sleeve.loadPose(sleevePose);
            arm.visible = armVisible;
            sleeve.visible = sleeveVisible;
        }
    }
}
