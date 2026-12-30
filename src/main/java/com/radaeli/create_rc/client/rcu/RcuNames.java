package com.radaeli.create_rc.client.rcu;

import com.radaeli.create_rc.permissions.RcuAccessPayloads;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The names of the RCUs that items on this client are bound to. An item only holds the RCU's identity, so that a rename
 * reaches every item: the name is asked of the server when a tooltip needs it, and again while it is shown.
 */
public final class RcuNames {
    private static final long REFRESH_MILLIS = 2_000;

    private record Known(String name, long askedAt) {
    }

    private static final Map<UUID, Known> KNOWN = new ConcurrentHashMap<>();

    private RcuNames() {
    }

    /** The last name heard of {@code rcuId}, empty without one or before the server answers. */
    public static String of(UUID rcuId) {
        if (Minecraft.getInstance().getConnection() == null) {
            return "";
        }
        long now = Util.getMillis();
        Known known = KNOWN.get(rcuId);
        String name = known == null ? "" : known.name();
        if (known == null || now - known.askedAt() > REFRESH_MILLIS) {
            KNOWN.put(rcuId, new Known(name, now));
            PacketDistributor.sendToServer(new RcuAccessPayloads.AskName(rcuId));
        }
        return name;
    }

    static void heard(UUID rcuId, String name) {
        KNOWN.put(rcuId, new Known(name, Util.getMillis()));
    }

    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        KNOWN.clear();
    }
}
