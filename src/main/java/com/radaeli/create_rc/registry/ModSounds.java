package com.radaeli.create_rc.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import static com.radaeli.create_rc.neoforge.CreateRcMod.MOD_ID;

/** Subtle audio cues introduced in phase 14 for pairing, FPV engagement, and camera switching. */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> PAIRING_BIND =
            register("pairing_bind");
    public static final DeferredHolder<SoundEvent, SoundEvent> FPV_ENGAGE =
            register("fpv_engage");
    public static final DeferredHolder<SoundEvent, SoundEvent> CAMERA_SWITCH =
            register("camera_switch");
    /** The transmitter raised into a pilot session with the FPV view on (A4.4). */
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSMITTER_CONNECT =
            register("transmitter_connect");
    /** The transmitter lowered out of its pilot session with the FPV view on. */
    public static final DeferredHolder<SoundEvent, SoundEvent> TRANSMITTER_DISCONNECT =
            register("transmitter_disconnect");

    /** The player's field of view widened, narrowed, or already at its limit (a small refusal). */
    public static final DeferredHolder<SoundEvent, SoundEvent> FOV_INCREASE =
            register("fov_increase");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOV_DECREASE =
            register("fov_decrease");
    public static final DeferredHolder<SoundEvent, SoundEvent> FOV_LIMIT =
            register("fov_limit");

    private ModSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MOD_ID, name);
        return SOUND_EVENTS.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }
}
