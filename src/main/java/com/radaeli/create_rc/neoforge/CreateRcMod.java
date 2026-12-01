package com.radaeli.create_rc.neoforge;

import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** NeoForge mod entry point. */
@Mod(CreateRcMod.MOD_ID)
public final class CreateRcMod {
    public static final String MOD_ID = "create_rc";
    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public CreateRcMod() {
        LOGGER.info("{} initialized on NeoForge", MOD_ID);
    }
}
