package com.radaeli.create_rc.client.fpv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlock;
import com.radaeli.create_rc.fpv.camera.FpvCameraBlockEntity;
import com.radaeli.create_rc.neoforge.CreateRcMod;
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
    /** The part of the way left that is covered in one tick. */
    private static final double CLOSING = 0.35;
    private static final Map<FpvCameraBlockEntity, Turn> TURNS = new WeakHashMap<>();

    private static final class Turn {
        double pitch;
        double at;
    }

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

    private static double pitch(FpvCameraBlockEntity camera, float partialTick) {
        double now = camera.getLevel() == null ? 0 : camera.getLevel().getGameTime() + partialTick;
        Turn turn = TURNS.get(camera);
        if (turn == null) {
            turn = new Turn();
            turn.pitch = camera.pitch();
            TURNS.put(camera, turn);
        } else {
            double left = (camera.pitch() - turn.pitch) * Math.pow(1 - CLOSING, Math.max(0, now - turn.at));
            turn.pitch = Math.abs(left) < 0.05 ? camera.pitch() : camera.pitch() - left;
        }
        turn.at = now;
        return turn.pitch;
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
        poseStack.mulPose(Axis.XP.rotationDegrees((float) pitch(camera, partialTick)));
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        BakedModel head = Minecraft.getInstance().getModelManager().getModel(model(state.getValue(FpvCameraBlock.OBSERVING)));
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(poseStack.last(),
                buffer.getBuffer(Sheets.cutoutBlockSheet()), null, head, 1F, 1F, 1F, light, overlay, ModelData.EMPTY,
                RenderType.cutout());
        poseStack.popPose();
    }
}
