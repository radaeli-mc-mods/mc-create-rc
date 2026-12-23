package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.radaeli.create_rc.fpv.goggles.FpvGoggles;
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

/**
 * Renders the 3D Industrial-Iron Dual-Optic FPV Goggles on players wearing them in the helmet slot, or in a
 * Curios slot whose rendering is on. Visible in third-person and through remote FPV cameras.
 *
 * <p>The goggles are two models: the straps, transceiver and battery, fixed on the head, and the optic, turned
 * about the hinge where they meet ({@link GogglesRig}). The optic rests pushed up on the forehead and comes down
 * over the eyes while the player has an FPV session, as {@link GogglesPoses} says. Worn from a Curios slot over a
 * helmet, the goggles are drawn a little larger, outside it.
 */
public final class FpvGogglesLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ModelResourceLocation STRAP = model("fpv_goggles_worn_strap");
    private static final ModelResourceLocation STRAP_BOUND = model("fpv_goggles_worn_strap_bound");
    private static final ModelResourceLocation OPTIC = model("fpv_goggles_worn_optic");
    private static final ModelResourceLocation OPTIC_BOUND = model("fpv_goggles_worn_optic_bound");
    /* The preview under review (GogglesLook): its lenses are a part of their own, lit while over the eyes. */
    private static final ModelResourceLocation NEW_STRAP = model("new_fpv_goggles_worn_strap");
    private static final ModelResourceLocation NEW_STRAP_BOUND = model("new_fpv_goggles_worn_strap_bound");
    private static final ModelResourceLocation NEW_OPTIC = model("new_fpv_goggles_worn_optic");
    private static final ModelResourceLocation NEW_OPTIC_BOUND = model("new_fpv_goggles_worn_optic_bound");
    private static final ModelResourceLocation NEW_LENS = model("new_fpv_goggles_worn_lens");
    private static final ModelResourceLocation NEW_LENS_LIVE = model("new_fpv_goggles_worn_lens_live");
    /** Scale of the goggles worn over a helmet, about the centre of the head. */
    private static final float OVER_HELMET_SCALE = 1.1F;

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
        event.register(NEW_STRAP);
        event.register(NEW_STRAP_BOUND);
        event.register(NEW_OPTIC);
        event.register(NEW_OPTIC_BOUND);
        event.register(NEW_LENS);
        event.register(NEW_LENS_LIVE);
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
        boolean bound = PairableItems.boundRcu(stack) != null;
        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        boolean overHelmet = !helmet.isEmpty() && !FpvGoggles.isGoggles(helmet);
        boolean preview = GogglesLook.of(stack) == GogglesLook.PREVIEW;
        GogglesRig.Fit fit = GogglesLook.of(stack).fit();
        float hinge = GogglesPoses.frame(player.getUUID()).hinge();
        VertexConsumer consumer = buffer.getBuffer(Sheets.cutoutBlockSheet());

        poseStack.pushPose();
        getParentModel().head.translateAndRotate(poseStack);
        poseStack.translate(0.0F, -0.25F, 0.0F);
        poseStack.mulPose(Axis.ZP.rotationDegrees(180.0F));
        if (overHelmet) {
            poseStack.scale(OVER_HELMET_SCALE, OVER_HELMET_SCALE, OVER_HELMET_SCALE);
        }
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        draw(poseStack, consumer, manager.getModel(preview ? bound ? NEW_STRAP_BOUND : NEW_STRAP : bound ? STRAP_BOUND : STRAP), packedLight);
        poseStack.translate(0.0F, (fit.pivotY() + fit.lift(hinge)) / 16.0F, (fit.pivotZ() - fit.forward(hinge)) / 16.0F);
        poseStack.mulPose(Axis.XP.rotationDegrees(fit.angleDegrees(hinge)));
        poseStack.translate(0.0F, -fit.pivotY() / 16.0F, -fit.pivotZ() / 16.0F);
        draw(poseStack, consumer, manager.getModel(preview ? bound ? NEW_OPTIC_BOUND : NEW_OPTIC
                : bound ? OPTIC_BOUND : OPTIC), packedLight);
        if (preview) {
            boolean live = hinge >= 1.0F;
            draw(poseStack, consumer, manager.getModel(live ? NEW_LENS_LIVE : NEW_LENS),
                    live ? LightTexture.FULL_BRIGHT : packedLight);
        }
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
