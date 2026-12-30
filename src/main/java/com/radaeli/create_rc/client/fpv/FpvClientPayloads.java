package com.radaeli.create_rc.client.fpv;

import com.radaeli.create_rc.fpv.net.FpvPayloads;
import com.radaeli.create_rc.fpv.net.RemoteBatchPayload;
import com.radaeli.create_rc.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.UUID;

/** Client handlers of the FPV payloads. Everything runs on the client thread, in arrival order. */
public final class FpvClientPayloads {
    private FpvClientPayloads() {
    }

    public static void start(FpvPayloads.Start payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            UUID previous = RemoteView.session();
            RemoteView.start(payload);
            // While the goggles are still coming down, the engage sound waits for them to lock over the eyes.
            if (!payload.session().equals(previous) && !GogglesPoses.engageWhenDown()) {
                playEngage();
            }
        });
    }

    public static void island(FpvPayloads.Island payload, IPayloadContext context) {
        context.enqueueWork(() -> ChunkIsland.apply(payload));
    }

    public static void camera(FpvPayloads.Camera payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            FpvPayloads.CameraView previous = RemoteView.camera();
            RemoteView.camera(payload);
            if (previous != null && !previous.cameraId().equals(payload.camera().cameraId())) {
                Minecraft minecraft = Minecraft.getInstance();
                float pitch = minecraft.level != null
                        ? 0.96F + minecraft.level.random.nextFloat() * 0.08F
                        : 1.0F;
                minecraft.getSoundManager()
                        .play(SimpleSoundInstance.forUI(ModSounds.CAMERA_SWITCH.get(), pitch, 0.30F));
            }
        });
    }

    public static void stop(FpvPayloads.Stop payload, IPayloadContext context) {
        context.enqueueWork(() -> RemoteView.stop(payload));
    }

    public static void reachStatus(FpvPayloads.ReachStatus payload, IPayloadContext context) {
        context.enqueueWork(() -> ReachHud.update(payload));
    }

    static void playEngage() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.FPV_ENGAGE.get(), 1.0F, 0.35F));
    }

    /** The field of view got wider (1) or narrower (-1), or could not go further (0). */
    static void playFov(int change) {
        SoundEvent sound = (change > 0 ? ModSounds.FOV_INCREASE : change < 0 ? ModSounds.FOV_DECREASE
                : ModSounds.FOV_LIMIT).get();
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F, 0.35F));
    }

    public static void goggles(FpvPayloads.GogglesPose payload, IPayloadContext context) {
        context.enqueueWork(() -> GogglesPoses.apply(payload.player(), payload.motion()));
    }

    public static void status(FpvPayloads.Status payload, IPayloadContext context) {
        context.enqueueWork(() -> FpvHud.status(payload));
    }

    public static void echo(FpvPayloads.Echo payload, IPayloadContext context) {
        context.enqueueWork(() -> FpvHud.echo(payload));
    }

    public static void batch(RemoteBatchPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> RemoteView.apply(payload));
    }
}
