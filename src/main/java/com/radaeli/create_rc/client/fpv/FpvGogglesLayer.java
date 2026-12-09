package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.create_rc.pairing.PairableItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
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
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Renders the 3D Industrial-Iron Dual-Optic FPV Goggles on players wearing them in the helmet slot, or in a
 * Curios slot whose rendering is on. Visible in third-person and through remote FPV cameras.
 */
public final class FpvGogglesLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ModelResourceLocation MODEL_UNBOUND = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "item/fpv_goggles_worn"));
    private static final ModelResourceLocation MODEL_BOUND = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID, "item/fpv_goggles_worn_bound"));

    public FpvGogglesLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(MODEL_UNBOUND);
        event.register(MODEL_BOUND);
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
        ModelManager manager = Minecraft.getInstance().getModelManager();
        BakedModel model = manager.getModel(PairableItems.boundRcu(stack) != null ? MODEL_BOUND : MODEL_UNBOUND);

        poseStack.pushPose();
        getParentModel().head.translateAndRotate(poseStack);
        poseStack.translate(0.0F, -0.25F, 0.0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(
                poseStack.last(),
                buffer.getBuffer(Sheets.cutoutBlockSheet()),
                null,
                model,
                1.0F, 1.0F, 1.0F,
                packedLight,
                OverlayTexture.NO_OVERLAY,
                ModelData.EMPTY,
                RenderType.cutout());
        poseStack.popPose();
    }
}
