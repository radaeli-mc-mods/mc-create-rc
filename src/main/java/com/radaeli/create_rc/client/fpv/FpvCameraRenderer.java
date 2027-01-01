package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlock;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlockEntity;
import com.radaeli.create_rc.neoforge.CreateRcMod;
import com.radaeli.ruilib.client.animation.AnimatedValue;
import com.radaeli.ruilib.client.animation.AnimationClock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Quaternionf;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws the head of an FPV camera, which turns about the pins of its fork ({@link FpvCameraBlockEntity#pitch}); the base
 * and the fork are the block's own model. A new angle is reached with a short turn; a camera seen for the first time is
 * already there.
 */
public final class FpvCameraRenderer implements BlockEntityRenderer<FpvCameraBlockEntity> {
    /** Ticks a turn to a new angle takes, here and in the camera's own image ({@link RemoteView}). */
    static final double TURN_TICKS = 8;
    private static final Map<FpvCameraBlockEntity, AnimatedValue> TURNS = new WeakHashMap<>();

    public FpvCameraRenderer(BlockEntityRendererProvider.Context context) {
    }

    private static ModelResourceLocation model(boolean observing) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(CreateRcMod.MOD_ID,
                "block/fpv_camera_head" + (observing ? "_observing" : "")));
    }

    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(model(false));
        event.register(model(true));
    }

    private static double pitch(FpvCameraBlockEntity camera) {
        return TURNS.computeIfAbsent(camera, key -> new AnimatedValue(TURN_TICKS))
                .follow(camera.pitch(), AnimationClock.ticks());
    }

    @Override
    public void render(FpvCameraBlockEntity camera, float partialTick, PoseStack poseStack, MultiBufferSource buffer,
                       int light, int overlay) {
        BlockState state = camera.getBlockState();
        if (!(state.getBlock() instanceof FpvCameraBlock)) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.mulPose(new Quaternionf(FpvCameraBlock.mount(state.getValue(FpvCameraBlock.FACING),
                state.getValue(FpvCameraBlock.HEADING))));
        poseStack.mulPose(Axis.XP.rotationDegrees((float) pitch(camera)));
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        BakedModel head = Minecraft.getInstance().getModelManager().getModel(model(state.getValue(FpvCameraBlock.OBSERVING)));
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poseStack.last(),
                buffer.getBuffer(Sheets.cutoutBlockSheet()), null, head, 1F, 1F, 1F, light, overlay, ModelData.EMPTY,
                RenderType.cutout());
        poseStack.popPose();
    }
}
