package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-side handler for RCU snapshots. A screen of the same RCU already open takes the snapshot; otherwise only a
 * snapshot that opens (the player right-clicked the RCU, or went back from the upgrades menu) brings up the home.
 */
public final class RcuAccessClientPayloads {
    private RcuAccessClientPayloads() {
    }

    public static void snapshot(RcuAccessPayloads.Snapshot payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.screen instanceof RcuUpgradesScreen upgrades && upgrades.isFor(payload.rcuId())
                    && payload.open()) {
                upgrades.backToHome(payload);
            } else if (minecraft.screen instanceof RcuSnapshotView current && current.isFor(payload.rcuId())) {
                current.update(payload);
            } else if (payload.open()) {
                minecraft.setScreen(new RcuHomeScreen(payload));
            }
        });
    }
}
