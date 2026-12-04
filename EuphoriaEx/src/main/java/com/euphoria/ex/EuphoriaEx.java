package com.euphoria.ex;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Точка входа мода EuphoriaEx сборки Euphoria.
 */
public class EuphoriaEx implements ModInitializer {

    public static final String MOD_ID = "euphoriaex";
    public static final Logger LOGGER = LoggerFactory.getLogger("EuphoriaEx");

    @Override
    public void onInitialize() {
        // Первой строкой: без остальных модов Euphoria этот мод не запускается.
        EuphoriaSuite.verify();
        LOGGER.info("[EuphoriaEx] Загружен");
    }
}
