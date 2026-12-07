package com.radaeli.create_rc.mixin.client;

import com.radaeli.create_rc.client.fpv.FpvAudio;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Routes the sounds of the player's own level while the FPV view replaces it ({@link FpvAudio}). The three points
 * are where a client level hands a sound to the sound manager: at a position (every positional path, the
 * player's own sounds included, ends in the private {@code playSound}), and bound to an entity.
 */
@Mixin(ClientLevel.class)
abstract class ClientLevelSoundMixin {
    @Inject(method = "playSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZJ)V",
            at = @At("HEAD"), cancellable = true)
    private void createRc$routeAtPosition(double x, double y, double z, SoundEvent sound, SoundSource source,
                                          float volume, float pitch, boolean distanceDelay, long seed,
                                          CallbackInfo ci) {
        switch (FpvAudio.route((ClientLevel) (Object) this, x, y, z)) {
            case PLAY -> {
            }
            case BODY -> {
                FpvAudio.playBody(sound, source, volume, pitch, seed);
                ci.cancel();
            }
            case SILENCE -> ci.cancel();
        }
    }

    @Inject(method = "playLocalSound(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void createRc$routeOnEntity(Entity entity, SoundEvent sound, SoundSource source, float volume,
                                        float pitch, CallbackInfo ci) {
        routeOnEntity(entity, sound, source, volume, pitch, ((ClientLevel) (Object) this).random.nextLong(), ci);
    }

    @Inject(method = "playSeededSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/Holder;Lnet/minecraft/sounds/SoundSource;FFJ)V",
            at = @At("HEAD"), cancellable = true)
    private void createRc$routeSeededOnEntity(Player except, Entity entity, Holder<SoundEvent> sound,
                                              SoundSource source, float volume, float pitch, long seed,
                                              CallbackInfo ci) {
        if (except != Minecraft.getInstance().player) {
            // The level would not play it either.
            return;
        }
        routeOnEntity(entity, sound.value(), source, volume, pitch, seed, ci);
    }

    private void routeOnEntity(Entity entity, SoundEvent sound, SoundSource source, float volume, float pitch,
                               long seed, CallbackInfo ci) {
        switch (FpvAudio.route((ClientLevel) (Object) this, entity)) {
            case PLAY -> {
            }
            case BODY -> {
                FpvAudio.playBody(sound, source, volume, pitch, seed);
                ci.cancel();
            }
            case SILENCE -> ci.cancel();
        }
    }
}
