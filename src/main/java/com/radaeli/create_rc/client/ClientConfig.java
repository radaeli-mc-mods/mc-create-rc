package com.radaeli.create_rc.client;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client settings, in {@code create_rc-client.toml}. Reads fall back to the default before the config loads. */
public final class ClientConfig {
    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue DEBUG_REACH_HUD;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("debug");
        DEBUG_REACH_HUD = builder.comment("Show the link range readout (distance, range, receivers) while goggles are worn.",
                        "A diagnostic aid for the remote link; the FPV HUD does not need it.")
                .define("reachHud", false);
        builder.pop();
        SPEC = builder.build();
    }

    private ClientConfig() {
    }

    public static boolean debugReachHud() {
        return SPEC.isLoaded() ? DEBUG_REACH_HUD.get() : DEBUG_REACH_HUD.getDefault();
    }
}
