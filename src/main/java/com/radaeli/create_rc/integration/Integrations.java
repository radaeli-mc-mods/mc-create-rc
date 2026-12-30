package com.radaeli.create_rc.integration;

import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.LoadingModList;

/**
 * The optional mods this mod integrates with, and whether each one is installed.
 *
 * <p>Only the subpackages of this package may reference classes of those mods, and only after asking here
 * (OptionalIsolationTest checks the compiled classes). This class itself references none, so it is safe to call
 * from anywhere, on both sides.
 */
public final class Integrations {
    public static final String TWEAKED = "create_tweaked_controllers";
    public static final String CURIOS = "curios";
    public static final String FTB_CHUNKS = "ftbchunks";
    public static final String VOXY = "voxy";
    /** Punchy!, animated first-person hands. */
    public static final String PUNCHY = "punchy";
    /** Punchy! Moves, animated players in third person. */
    public static final String PUNCHY_MOVES = "punchy_moves";

    private Integrations() {
    }

    public static boolean tweaked() {
        return isLoaded(TWEAKED);
    }

    public static boolean curios() {
        return isLoaded(CURIOS);
    }

    public static boolean ftbChunks() {
        return isLoaded(FTB_CHUNKS);
    }

    public static boolean voxy() {
        return isLoaded(VOXY);
    }

    public static boolean punchy() {
        return isLoaded(PUNCHY);
    }

    public static boolean punchyMoves() {
        return isLoaded(PUNCHY_MOVES);
    }

    /** Works before the mods are constructed too, when only the loading list exists. */
    public static boolean isLoaded(String modId) {
        ModList mods = ModList.get();
        if (mods != null) {
            return mods.isLoaded(modId);
        }
        return LoadingModList.get().getModFileById(modId) != null;
    }
}
