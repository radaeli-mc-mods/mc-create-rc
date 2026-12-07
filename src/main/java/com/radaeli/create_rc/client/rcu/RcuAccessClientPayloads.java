package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client-side handler for RCU access screen snapshots. */
public final class RcuAccessClientPayloads {
    private RcuAccessClientPayloads() {
    }

    public static void snapshot(RcuAccessPayloads.Snapshot payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen instanceof RcuAccessScreen current && current.isFor(payload.rcuId())) {
                current.update(payload);
            } else {
                minecraft.setScreen(new RcuAccessScreen(payload));
            }
        });
    }
}
