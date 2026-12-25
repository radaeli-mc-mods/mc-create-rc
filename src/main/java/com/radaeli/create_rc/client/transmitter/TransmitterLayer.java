package com.radaeli.create_rc.client.transmitter;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.transmitter.TransmitterItem;
import com.radaeli.create_rc.transmitter.TransmitterMotion;
import com.radaeli.create_rc.transmitter.TransmitterRig;
import com.radaeli.create_rc.transmitter.TransmitterShape;
import com.radaeli.create_rc.transmitter.Transmitters;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

import java.util.UUID;

/**
 * Draws the worn transmitter and its neck strap on players, in third person and through FPV cameras: hanging on
 * the belly, carried while it is put on, or held up at the chest in use, wherever {@link TransmitterArms} placed
 * it this frame.
 *
 * <p>The strap hooks onto steel lugs at both rear corners of the top edge: from each, a snap hook, the webbing's
 * sewn loop, the webbing with its slide buckle up to the chest, then a padded band over the shoulders and across
 * the back. While the transmitter is put on, the webbing goes to the hand that takes it over the head instead. Worn from Curios over a chestplate, it all sits a little further out.
 */
public final class TransmitterLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    /** How far out the transmitter and strap sit over a chestplate, in pixels. */
    private static final float OVER_ARMOUR = 1.2F;

    public TransmitterLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (net.minecraft.client.resources.PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new TransmitterLayer(renderer));
            }
        }
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int light, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw,
                       float headPitch) {
        if (player.isInvisible()) {
            return;
        }
        ItemStack stack = Transmitters.wornVisibly(player);
        if (!(stack.getItem() instanceof TransmitterItem item)) {
            return;
        }
        UUID id = player.getUUID();
        TransmitterMotion.Frame frame = TransmitterPoses.frame(id);
        PlayerModel<AbstractClientPlayer> model = getParentModel();
        ModelPart body = model.body;
        TransmitterRig.Placement placement = TransmitterArms.placed(id);
        if (placement == null) {
            placement = TransmitterArms.placement(item.tier(), frame, model, TransmitterPoses.equipsWithRight(id),
                    new float[]{body.zRot, body.yRot, body.xRot}, new float[]{body.x, body.y, body.z}, 0F);
        }
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        boolean overArmour = !chest.isEmpty() && !Transmitters.isTransmitter(chest);
        float out = overArmour ? OVER_ARMOUR : 0F;

        poseStack.pushPose();
        body.translateAndRotate(poseStack);
        // Body space (y down, x to the player's left) to rig space (y up, x to the right), in pixels.
        poseStack.mulPose(Axis.ZP.rotationDegrees(180F));
        poseStack.translate(0F, 0F, -out / 16F);
        boolean own = player == net.minecraft.client.Minecraft.getInstance().player;
        boolean lit = TransmitterInputs.lit(stack, id, own);
        TransmitterRenderer.draw(poseStack, buffer, light, item.tier(), lit, TransmitterInputs.beacon(lit, id), placement,
                1F / 16F, TransmitterRig.SCALE, frame, TransmitterPoses.sticks(id), TransmitterInputs.controls(id));

        poseStack.scale(1F / 16F, 1F / 16F, 1F / 16F);
        TransmitterRenderer.strap(poseStack, buffer, light, 1F, strap(item.tier().shape(), frame, placement, model, id, out));
        poseStack.popPose();
    }

    private static TransmitterRenderer.Strap strap(TransmitterShape shape, TransmitterMotion.Frame frame, TransmitterRig.Placement placement,
                                                   PlayerModel<AbstractClientPlayer> model, UUID id, float out) {
        float[] front = {0F, 0F, -1F};
        float[] up = {0F, 1F, 0F};
        float[] back = {0F, 0F, 1F};
        TransmitterRenderer.Strap strap = new TransmitterRenderer.Strap();

        float on = frame.strapOn();
        float[] hand = null;
        if (on < 1F) {
            // The strap is in the hand that takes it over the head.
            boolean strapRight = !TransmitterPoses.equipsWithRight(id);
            ModelPart arm = strapRight ? model.rightArm : model.leftArm;
            float[] end = TransmitterRig.handEnd(new float[]{arm.x, arm.y, arm.z}, arm.zRot, arm.yRot, arm.xRot);
            ModelPart body = model.body;
            hand = TransmitterRig.rootToRig(end, new float[]{body.zRot, body.yRot, body.xRot},
                    new float[]{body.x, body.y, body.z});
            hand[2] += out;
        }
        for (boolean right : new boolean[]{false, true}) {
            float[] chest = outward(TransmitterRig.side(TransmitterRig.STRAP_FRONT, right), out);
            float[] anchor = chest;
            if (hand != null) {
                float spread = right ? 0.6F : -0.6F;
                float[] held = {hand[0] + spread, hand[1], hand[2]};
                anchor = lerp(held, chest, on);
            }
            float[] hook = TransmitterRig.modelToSpace(placement, shape.hook(right), TransmitterRig.SCALE);
            float[] via = shape.strapVia(right);
            if (via == null) {
                TransmitterRenderer.strapEnd(strap, hook, anchor, front, 1F);
            } else {
                // Up the side of the closed case and over its edge; straight to the chest once the lid is open.
                float[] over = TransmitterRig.modelToSpace(placement, via, TransmitterRig.SCALE);
                float[] straight = lerp(hook, anchor, 0.5F);
                float[] bend = lerp(over, straight, Math.max(frame.keypad(), 1F - on));
                TransmitterRenderer.strapEnd(strap, hook, bend, new float[]{right ? 1F : -1F, 0F, 0F}, 1F);
                strap.ribbons().add(TransmitterRenderer.Ribbon.of(front, TransmitterRig.WEBBING_WIDTH,
                        TransmitterRig.WEBBING_THICKNESS, TransmitterRenderer.WEBBING, bend, anchor));
            }
            if (on > 0.5F) {
                // The padded part over the shoulder, from the chest round to the back.
                strap.ribbons().add(TransmitterRenderer.Ribbon.of(up, TransmitterRig.PAD_WIDTH,
                        TransmitterRig.PAD_THICKNESS, TransmitterRenderer.PAD, chest,
                        outward(TransmitterRig.side(TransmitterRig.STRAP_SHOULDER, right), out),
                        outward(TransmitterRig.side(TransmitterRig.STRAP_BACK, right), out)));
            }
        }
        if (on > 0.5F) {
            strap.ribbons().add(TransmitterRenderer.Ribbon.of(back, TransmitterRig.PAD_WIDTH * 1.2F,
                    TransmitterRig.PAD_THICKNESS, TransmitterRenderer.PAD,
                    outward(TransmitterRig.side(TransmitterRig.STRAP_BACK, false), out),
                    outward(TransmitterRig.side(TransmitterRig.STRAP_BACK, true), out)));
        }
        return strap;
    }

    /** A point of the strap pushed out over a chestplate: forward in front, backward behind, and to the side. */
    private static float[] outward(float[] p, float out) {
        if (out == 0F) {
            return p;
        }
        return new float[]{p[0] * 1.15F, p[1], p[2] + (p[2] < 0F ? 0F : 2F * out)};
    }

    private static float[] lerp(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t};
    }
}
