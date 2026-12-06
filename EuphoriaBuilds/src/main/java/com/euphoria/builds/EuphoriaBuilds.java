package com.euphoria.builds;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Точка входа мода EuphoriaBuilds сборки Euphoria.
 */
public class EuphoriaBuilds implements ModInitializer {

    public static final String MOD_ID = "euphoriabuilds";
    public static final Logger LOGGER = LoggerFactory.getLogger("EuphoriaBuilds");

    @Override
    public void onInitialize() {
        // Первой строкой: без остальных модов Euphoria этот мод не запускается.
        EuphoriaSuite.verify();
        LOGGER.info("[EuphoriaBuilds] Загружен");
    }
}
