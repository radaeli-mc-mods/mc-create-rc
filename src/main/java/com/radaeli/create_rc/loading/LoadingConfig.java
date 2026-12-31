package com.radaeli.create_rc.loading;

import com.radaeli.create_rc.range.RangeSettings;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Administrative settings (PRD 8.6, 17), in the server config {@code create_rc-server.toml}. Every default is
 * the PRD's provisional proposal, not a measured value (plan D08; values are fixed in phase 13).
 *
 * <p>Reads fall back to the default when the config is not loaded yet, so code that runs before the server
 * starts, or in a unit test, never fails on a missing config.
 */
public final class LoadingConfig {
    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue REMOTE_LOADING;
    private static final ModConfigSpec.IntValue MAX_PER_PLAYER;
    private static final ModConfigSpec.IntValue MAX_GLOBAL;
    private static final ModConfigSpec.IntValue SIMULATION_RADIUS;
    private static final ModConfigSpec.IntValue ANTICIPATION;
    private static final ModConfigSpec.BooleanValue TERRAIN_GENERATION;
    private static final ModConfigSpec.IntValue GRACE_TICKS;
    private static final ModConfigSpec.IntValue LOAD_TIMEOUT_TICKS;
    private static final ModConfigSpec.IntValue FPV_VIEW_DISTANCE;
    private static final ModConfigSpec.BooleanValue FPV_LOCAL_VIEW;
    private static final ModConfigSpec.IntValue FPV_LOCAL_VIEW_MAX_DISTANCE;
    private static final ModConfigSpec.IntValue MAX_FPV_SESSIONS;
    private static final ModConfigSpec.IntValue FPV_BYTES_PER_TICK;
    private static final ModConfigSpec.IntValue RANGE_TIER1;
    private static final ModConfigSpec.IntValue RANGE_TIER2;
    private static final ModConfigSpec.IntValue RANGE_TIER3;
    private static final ModConfigSpec.BooleanValue RANGE_TIER4_UNLIMITED;
    private static final ModConfigSpec.IntValue RANGE_TIER4_BLOCKS;
    private static final ModConfigSpec.DoubleValue RANGE_DEGRADATION_ZONE;
    private static final ModConfigSpec.BooleanValue RANGE_CROSSES_DIMENSIONS;
    private static final ModConfigSpec.IntValue NEARBY_SIGNAL_RANGE;
    private static final ModConfigSpec.BooleanValue DEBUG_LOGGING;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.comment("Remote loading of sublevels used by pilot and FPV sessions.",
                "Defaults are provisional (PRD 8.6) and will be adjusted by profiling.").push("loading");
        REMOTE_LOADING = builder.comment("Whether sessions may keep a sublevel and the chunks around it loaded.",
                        "When false, sessions only work on installations that are loaded naturally or by other means.")
                .define("remoteLoading", true);
        MAX_PER_PLAYER = builder.comment("Distinct sublevels one player's sessions may keep loaded.")
                .defineInRange("maxSublevelsPerPlayer", 2, 0, 64);
        MAX_GLOBAL = builder.comment("Distinct sublevels all sessions together may keep loaded.",
                        "A sublevel counts once, however many sessions, players or RCUs use it.")
                .defineInRange("maxSublevelsGlobal", 16, 0, 1024);
        SIMULATION_RADIUS = builder.comment("Extra radius, in chunks, around the structure's physical bounds.")
                .defineInRange("simulationRadius", 4, 0, 16);
        ANTICIPATION = builder.comment("Chunks requested ahead of a moving structure, in chunks. 0 disables it.")
                .defineInRange("anticipationChunks", 2, 0, 16);
        TERRAIN_GENERATION = builder.comment("Whether loading may generate chunks that were never generated.",
                        "When false, only the chunk under the structure and its anticipation are checked;",
                        "the edges of the region may still be generated (see ARQUITETURA F4-06).")
                .define("allowTerrainGeneration", true);
        GRACE_TICKS = builder.comment("Ticks a sublevel stays loaded after its last session ends (20 = 1 s).")
                .defineInRange("gracePeriodTicks", 100, 0, 20 * 60);
        LOAD_TIMEOUT_TICKS = builder.comment("Ticks a session may wait for its sublevel to load before it closes.")
                .defineInRange("loadTimeoutTicks", 600, 20, 20 * 120);
        builder.pop();
        builder.comment("FPV observation.").push("fpv");
        FPV_VIEW_DISTANCE = builder.comment("Maximum radius, in chunks, streamed around a remote camera.",
                        "The client's own render distance also limits it.")
                .defineInRange("viewDistance", 8, 2, 32);
        FPV_LOCAL_VIEW = builder.comment("A camera in the observing player's dimension is drawn with the player's own world:",
                        "the server adds an island of chunks around the camera to what the player's client receives.",
                        "Off: every view is streamed.")
                .define("localView", true);
        FPV_LOCAL_VIEW_MAX_DISTANCE = builder.comment("Farthest a camera may be from its observer, in chunks, for the view to be local.",
                        "Beyond it (or in another dimension) the view is streamed. A view enters local mode 16 chunks inside it.")
                .defineInRange("localViewMaxDistance", 256, 2, 4096);
        MAX_FPV_SESSIONS = builder.comment("Simultaneous FPV sessions on the server.")
                .defineInRange("maxSessions", 16, 0, 256);
        FPV_BYTES_PER_TICK = builder.comment("Chunk data, in bytes before compression, sent to one FPV viewer per tick.",
                        "Chunks the viewer's own client already holds are copied there and do not count.")
                .defineInRange("bytesPerTick", 262144, 16384, 8388608);
        builder.pop();
        builder.comment("Range of the antenna in the Remote Control Unit, which limits the extended link and the FPV view.",
                "Without an antenna only Create's own link range applies.").push("range");
        RANGE_TIER1 = builder.comment("Range of the copper antenna, in blocks.")
                .defineInRange("tier1Blocks", 512, 1, 10_000_000);
        RANGE_TIER2 = builder.comment("Range of the brass antenna, in blocks.")
                .defineInRange("tier2Blocks", 2048, 1, 10_000_000);
        RANGE_TIER3 = builder.comment("Range of the dish antenna, in blocks.")
                .defineInRange("tier3Blocks", 4096, 1, 10_000_000);
        RANGE_TIER4_UNLIMITED = builder.comment("Whether the ender antenna has no range limit.",
                        "When false, it reaches tier4Blocks instead.")
                .define("tier4Unlimited", true);
        RANGE_TIER4_BLOCKS = builder.comment("Range of the ender antenna, in blocks, when it is not unlimited.")
                .defineInRange("tier4Blocks", 16384, 1, 10_000_000);
        RANGE_DEGRADATION_ZONE = builder.comment("The last fraction of a range where the link degrades: static in the FPV view",
                        "and falling signal bars on the HUD, with a warning from halfway into it.")
                .defineInRange("degradationZone", 0.30, 0.0, 0.9);
        RANGE_CROSSES_DIMENSIONS = builder.comment("Whether an unlimited antenna also reaches other dimensions.",
                        "When false, it is unlimited only within the dimension of the installation.")
                .define("unlimitedCrossesDimensions", true);
        builder.pop();
        builder.comment("The signals a transmitter's screen offers to pick from.").push("signals");
        NEARBY_SIGNAL_RANGE = builder.comment("How far from the player, in blocks, Redstone Links are listed besides those of the bound vehicle.",
                        "0 lists only the bound vehicle's.")
                .defineInRange("nearbyRange", 64, 0, 256);
        builder.pop();
        DEBUG_LOGGING = builder.comment("Logs every loading and streaming decision.").define("debugLogging", false);
        SPEC = builder.build();
    }

    /** Values set by development tests; empty in normal play. Keyed by the getter name. */
    private static final Map<String, Object> OVERRIDES = new HashMap<>();

    private LoadingConfig() {
    }

    /** Development tests only: replaces the value read by the getter {@code name} until {@link #clearOverrides}. */
    public static void override(String name, Object value) {
        OVERRIDES.put(name, value);
    }

    public static void clearOverrides() {
        OVERRIDES.clear();
    }

    public static boolean remoteLoading() {
        return read("remoteLoading", REMOTE_LOADING::get, true);
    }

    public static int maxSublevelsPerPlayer() {
        return read("maxSublevelsPerPlayer", MAX_PER_PLAYER::get, 2);
    }

    public static int maxSublevelsGlobal() {
        return read("maxSublevelsGlobal", MAX_GLOBAL::get, 16);
    }

    /** How far from the player links are offered as signals to pick, in blocks. */
    public static int nearbySignalRange() {
        return read("nearbySignalRange", NEARBY_SIGNAL_RANGE::get, 64);
    }

    public static int simulationRadius() {
        return read("simulationRadius", SIMULATION_RADIUS::get, 4);
    }

    public static int anticipationChunks() {
        return read("anticipationChunks", ANTICIPATION::get, 2);
    }

    public static boolean allowTerrainGeneration() {
        return read("allowTerrainGeneration", TERRAIN_GENERATION::get, true);
    }

    public static int gracePeriodTicks() {
        return read("gracePeriodTicks", GRACE_TICKS::get, 100);
    }

    public static int loadTimeoutTicks() {
        return read("loadTimeoutTicks", LOAD_TIMEOUT_TICKS::get, 600);
    }

    public static int fpvViewDistance() {
        return read("fpvViewDistance", FPV_VIEW_DISTANCE::get, 8);
    }

    public static boolean fpvLocalView() {
        return read("fpvLocalView", FPV_LOCAL_VIEW::get, true);
    }

    public static int fpvLocalViewMaxDistance() {
        return read("fpvLocalViewMaxDistance", FPV_LOCAL_VIEW_MAX_DISTANCE::get, 256);
    }

    public static int fpvBytesPerTick() {
        return read("fpvBytesPerTick", FPV_BYTES_PER_TICK::get, 262144);
    }

    public static int maxFpvSessions() {
        return read("maxFpvSessions", MAX_FPV_SESSIONS::get, 16);
    }

    /** The range section of the config: antenna ranges, degradation zone and dimension rule. */
    public static RangeSettings rangeSettings() {
        return read("rangeSettings", () -> new RangeSettings(RANGE_TIER1.get(), RANGE_TIER2.get(), RANGE_TIER3.get(),
                RANGE_TIER4_UNLIMITED.get(), RANGE_TIER4_BLOCKS.get(), RANGE_DEGRADATION_ZONE.get(),
                RANGE_CROSSES_DIMENSIONS.get()), RangeSettings.DEFAULTS);
    }

    public static boolean debugLogging() {
        return read("debugLogging", DEBUG_LOGGING::get, false);
    }

    @SuppressWarnings("unchecked")
    private static <T> T read(String name, Supplier<T> value, T fallback) {
        Object overridden = OVERRIDES.get(name);
        if (overridden != null) {
            return (T) overridden;
        }
        try {
            return SPEC.isLoaded() ? value.get() : fallback;
        } catch (IllegalStateException notLoaded) {
            return fallback;
        }
    }
}
