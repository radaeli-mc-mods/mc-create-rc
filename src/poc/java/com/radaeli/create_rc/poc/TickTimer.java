package com.radaeli.create_rc.poc;

import net.minecraft.gametest.framework.GameTestServer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.concurrent.locks.LockSupport;

/**
 * Wall-clock duration of the last completed server tick, for POC measurements.
 *
 * <p>The GameTest server does not sleep between ticks, which gives asynchronous chunk
 * generation far less time per tick than a real server would. It is paced at 20 TPS here,
 * after the tick was measured.
 */
public final class TickTimer {
    private static final long TICK_NANOS = 50_000_000L;
    private static long started;
    private static double lastMillis;
    private static long paced;

    private TickTimer() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> started = System.nanoTime());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            lastMillis = (System.nanoTime() - started) / 1_000_000.0;
            if (event.getServer() instanceof GameTestServer) {
                pace();
            }
        });
    }

    private static void pace() {
        long remaining = TICK_NANOS - (System.nanoTime() - paced);
        if (remaining > 0) {
            LockSupport.parkNanos(remaining);
        }
        paced = System.nanoTime();
    }

    public static double lastTickMillis() {
        return lastMillis;
    }
}
