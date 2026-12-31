package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.fpv.goggles.GogglesPutOn;
import com.radaeli.create_rc.fpv.goggles.GogglesRig;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.pairing.PairableItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Renders the FPV Goggles on players wearing them in the helmet slot, or in a
 * Curios slot whose rendering is on. Visible in third-person and through remote FPV cameras.
 *
 * <p>The goggles are three models: the straps, fixed on the head, the optic, which slides ({@link GogglesRig}), and
 * its lenses, lit while over the eyes. The optic rests pushed up on the forehead and comes down over the eyes while the player has an FPV session, as {@link GogglesPoses} says. Worn from a Curios slot over a
 * helmet, the goggles are drawn a little larger, outside it.
 */
public final class FpvGogglesLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ModelResourceLocation STRAP = model("fpv_goggles_worn_strap");
    private static final ModelResourceLocation STRAP_BOUND = model("fpv_goggles_worn_strap_bound");
    private static final ModelResourceLocation OPTIC = model("fpv_goggles_worn_optic");
    private static final ModelResourceLocation OPTIC_BOUND = model("fpv_goggles_worn_optic_bound");
    /** The lenses, a part of their own: lit while over the eyes. */
    private static final ModelResourceLocation LENS = model("fpv_goggles_worn_lens");
    private static final ModelResourceLocation LENS_LIVE = model("fpv_goggles_worn_lens_live");
    /** Scale of the goggles worn over a helmet, about the centre of the head: at 1.1 they lie on the helmet's outer layer. */
    private static final float OVER_HELMET_SCALE = 1.12F;

    public FpvGogglesLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    private static ModelResourceLocation model(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "item/" + name));
    }

    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(STRAP);
        event.register(STRAP_BOUND);
        event.register(OPTIC);
        event.register(OPTIC_BOUND);
        event.register(LENS);
        event.register(LENS_LIVE);
    }

    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (net.minecraft.client.resources.PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new FpvGogglesLayer(renderer));
            }
        }
    }

    @Override
    public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, AbstractClientPlayer player,
                       float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks,
                       float netHeadYaw, float headPitch) {
        if (player.isInvisible()) {
            return;
        }
        ItemStack stack = FpvGoggles.wornVisibly(player);
        if (stack.isEmpty()) {
            return;
        }
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        boolean overHelmet = !helmet.isEmpty() && !FpvGoggles.isGoggles(helmet);
        float hinge = GogglesPoses.frame(player.getUUID()).hinge();

        GogglesPutOn.Pose putOn = GogglesPoses.putOn(player.getUUID());
        Matrix4f placed = putOn == null ? null : GogglesArms.placed(player.getUUID());
        poseStack.pushPose();
        if (placed != null) {
            poseStack.mulPose(new Matrix4f().scaling(1.0F / 16.0F).mul(placed).scale(16.0F));
            drawParts(poseStack, buffer, packedLight, stack, putOn.held(), putOn);
        } else {
            getParentModel().head.translateAndRotate(poseStack);
            float scale = overHelmet ? OVER_HELMET_SCALE : 1.0F;
            poseStack.translate(0.0F, -0.25F, 0.0F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
            poseStack.scale(scale, scale, scale);
            poseStack.translate(-0.5F, -0.5F, -0.5F);
            drawParts(poseStack, buffer, packedLight, stack, hinge, null);
        }
        poseStack.popPose();
    }

    /**
     * Draws the goggles from their own space, in blocks.
     *
     * @param putOn how they are being put on, or {@code null}
     */
    static void drawParts(PoseStack poseStack, MultiBufferSource buffer, int packedLight, ItemStack stack, float hinge,
                           @Nullable GogglesPutOn.Pose putOn) {
        ModelManager manager = Minecraft.getInstance().getModelManager();
        boolean bound = PairableItems.boundRcu(stack) != null;
        VertexConsumer consumer = buffer.getBuffer(Sheets.cutoutBlockSheet());
        poseStack.pushPose();
        poseStack.pushPose();
        if (putOn != null) {
            // Swung about its ends on the goggles (GogglesPutOn.strapPoint).
            poseStack.translate(0.5F, GogglesPutOn.STRAP_Y / 16.0F, GogglesPutOn.STRAP_Z / 16.0F);
            poseStack.mulPose(Axis.XP.rotationDegrees(-GogglesPutOn.strapDegrees(putOn.open())));
            poseStack.scale(GogglesPutOn.WIDER, 1.0F, GogglesPutOn.stretch(putOn.open()));
            poseStack.translate(-0.5F, -GogglesPutOn.STRAP_Y / 16.0F, -GogglesPutOn.STRAP_Z / 16.0F);
        }
        draw(poseStack, consumer, manager.getModel(bound ? STRAP_BOUND : STRAP), packedLight);
        poseStack.popPose();
        poseStack.translate(0.0F, (GogglesRig.PIVOT_Y + GogglesRig.lift(hinge)) / 16.0F, (GogglesRig.PIVOT_Z - GogglesRig.forward(hinge)) / 16.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(GogglesRig.angleDegrees(hinge)));
        poseStack.translate(0.0F, -GogglesRig.PIVOT_Y / 16.0F, -GogglesRig.PIVOT_Z / 16.0F);
        draw(poseStack, consumer, manager.getModel(bound ? OPTIC_BOUND : OPTIC), packedLight);
        boolean live = putOn == null && hinge >= 1.0F;
        draw(poseStack, consumer, manager.getModel(live ? LENS_LIVE : LENS), live ? LightTexture.FULL_BRIGHT : packedLight);
        poseStack.popPose();
    }

    private static void draw(PoseStack poseStack, VertexConsumer consumer, BakedModel model, int packedLight) {
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(
                poseStack.last(),
                consumer,
                null,
                model,
                1.0F, 1.0F, 1.0F,
                packedLight,
                OverlayTexture.NO_OVERLAY,
                ModelData.EMPTY,
                RenderType.cutout());
    }
}
