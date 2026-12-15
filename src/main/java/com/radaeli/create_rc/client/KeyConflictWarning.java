package com.radaeli.create_rc.client;

import com.radaeli.create_rc.client.fpv.FpvKeys;
import com.radaeli.create_rc.client.transmitter.TransmitterInput;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Tells the player, once per login, when one of this mod's keys shares its key with another mapping (another mod's
 * shader or map keys, say). The check runs on the first client tick with a player after logging in, when every mod's
 * mappings and the saved controls are loaded.
 */
public final class KeyConflictWarning {
    private static boolean pending;

    private KeyConflictWarning() {
    }

    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        pending = true;
    }

    public static void onClientTick(ClientTickEvent.Post event) {
        if (!pending) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        pending = false;
        List<KeyMapping> ours = List.of(FpvKeys.TOGGLE, FpvKeys.CAMERA_PREVIOUS, FpvKeys.CAMERA_NEXT,
                FpvKeys.FOV_DECREASE, FpvKeys.FOV_INCREASE, FpvKeys.FOV_RESET, FpvKeys.HUD_EDITOR,
                TransmitterInput.TOGGLE, TransmitterInput.CONFIGURE);
        for (KeyMapping mine : ours) {
            if (mine.isUnbound()) {
                continue;
            }
            for (KeyMapping other : minecraft.options.keyMappings) {
                if (other == mine || ours.contains(other) || other.isUnbound() || !mine.same(other)
                        || !mine.getKeyConflictContext().conflicts(other.getKeyConflictContext())
                        || !mine.hasKeyModifierConflict(other)) {
                    continue;
                }
                player.displayClientMessage(Component.translatable("message.create_rc.key_conflict",
                        mine.getTranslatedKeyMessage(), Component.translatable(mine.getName()),
                        Component.translatable(other.getName()), Component.translatable(other.getCategory())),
                        false);
            }
        }
    }
}
