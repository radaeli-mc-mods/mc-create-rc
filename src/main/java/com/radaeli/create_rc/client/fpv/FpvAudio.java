package com.radaeli.create_rc.client.fpv;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;

/**
 * Sound while observing (PRD 11.4). The listener follows the main camera, so it is at the remote camera while
 * its frames are shown, and the remote level's sounds are heard where they happen there. The player's own level
 * keeps playing sounds at positions that mean nothing to that listener (often in another dimension), so while
 * the view is replaced:
 *
 * <ul>
 *     <li>sounds of the player's own body (hurt, death, eating: anything played at the player) are heard without
 *     a position, at full volume, so damage is never missed;</li>
 *     <li>every other positional sound of the player's own level is not played;</li>
 *     <li>sounds without a position (music, interface, ambience around the player) are left alone.</li>
 * </ul>
 *
 * Leaving the view gives everything back at once: the listener returns with the main camera on the next frame.
 */
public final class FpvAudio {
    /** Sounds this close to the player's position are the body's own. */
    private static final double BODY_RADIUS_SQR = 1.5 * 1.5;

    public enum Route { PLAY, SILENCE, BODY }

    private FpvAudio() {
    }

    private static boolean filters(ClientLevel level) {
        return FpvHud.replacesView() && !RemoteView.isRemoteLevel(level);
    }

    /** What to do with a sound {@code level} plays at a position. */
    public static Route route(ClientLevel level, double x, double y, double z) {
        if (!filters(level)) {
            return Route.PLAY;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.level() == level && player.distanceToSqr(x, y, z) <= BODY_RADIUS_SQR
                ? Route.BODY : Route.SILENCE;
    }

    /** What to do with a sound {@code level} plays on {@code entity}. */
    public static Route route(ClientLevel level, Entity entity) {
        if (!filters(level)) {
            return Route.PLAY;
        }
        return entity == Minecraft.getInstance().player ? Route.BODY : Route.SILENCE;
    }

    /** Plays a sound of the player's own body without a position. */
    public static void playBody(SoundEvent sound, SoundSource source, float volume, float pitch, long seed) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound.getLocation(), source, volume,
                pitch, RandomSource.create(seed), false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true));
    }
}
