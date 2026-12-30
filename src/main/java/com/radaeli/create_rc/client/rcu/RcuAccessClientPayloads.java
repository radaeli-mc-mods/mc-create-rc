package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client-side handler for RCU snapshots: they refresh the screen of the same RCU, if it is open. */
public final class RcuAccessClientPayloads {
    private RcuAccessClientPayloads() {
    }

    public static void snapshot(RcuAccessPayloads.Snapshot payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (Minecraft.getInstance().screen instanceof RcuScreen screen && screen.isFor(payload.rcuId())) {
                screen.update(payload);
            }
        });
    }

    public static void unitName(RcuAccessPayloads.UnitName payload, IPayloadContext context) {
        context.enqueueWork(() -> RcuNames.heard(payload.rcuId(), payload.name()));
    }
}
