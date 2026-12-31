package com.radaeli.create_rc.client;

import com.radaeli.create_rc.client.fpv.FpvClient;
import com.radaeli.create_rc.client.fpv.GogglesPoses;
import com.radaeli.create_rc.client.hud.EquipmentIndicators;
import com.radaeli.create_rc.client.hud.RetractingHud;
import com.radaeli.create_rc.client.rcu.RcuClient;
import com.radaeli.create_rc.client.rcu.RcuNames;
import com.radaeli.create_rc.client.transmitter.TransmitterClient;
import com.radaeli.create_rc.client.transmitter.TransmitterHud;
import com.radaeli.create_rc.client.transmitter.TransmitterPoses;
import com.radaeli.create_rc.equipment.HandEquip;
import com.radaeli.create_rc.integration.Integrations;
import com.radaeli.create_rc.integration.punchy.PunchyHands;
import com.radaeli.create_rc.transmitter.TransmitterItem;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only event hooks. Only called on the physical client, so nothing in this package is loaded on a
 * dedicated server.
 */
public final class ClientHooks {
    private ClientHooks() {
    }

    public static void register(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(PilotActivityTracker::onClientTick);
        NeoForge.EVENT_BUS.addListener(PilotActivityTracker::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(RcuNames::onLoggingOut);
        ItemTooltips.register(modBus);
        FpvClient.register(modBus);
        TransmitterClient.register(modBus);
        NeoForge.EVENT_BUS.addListener(KeyConflictWarning::onLoggingIn);
        NeoForge.EVENT_BUS.addListener(KeyConflictWarning::onClientTick);
        RcuClient.register(modBus);
        modBus.addListener(TransmitterHud::register);
        modBus.addListener(EquipmentIndicators::register);
        RetractingHud.register();
        HandEquip.setClient(new HandEquip.Client() {
            @Override
            public boolean transmitterBusy(Player player) {
                return TransmitterPoses.handsBusy(player.getUUID());
            }

            @Override
            public void puttingOn(Player player, Item item, boolean rightHand) {
                if (item instanceof TransmitterItem) {
                    TransmitterPoses.puttingOn(player.getUUID(), rightHand);
                } else {
                    GogglesPoses.puttingOn(player.getUUID(), rightHand);
                }
            }
        });
        if (Integrations.punchy()) {
            modBus.addListener(FMLClientSetupEvent.class, event -> event.enqueueWork(PunchyHands::register));
        }
    }
}
