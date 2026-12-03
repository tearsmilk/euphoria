package com.euphoria.client;

import net.fabricmc.api.ClientModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Точка входа клиентского мода EuphoriaClient.
 *
 * <p>Подмена ванильных экранов выполняется миксином
 * {@code com.euphoria.client.mixin.client.MinecraftClientMixin}, который
 * перехватывает {@code MinecraftClient.setScreen} и подставляет наши экраны.
 */
public class EuphoriaClient implements ClientModInitializer {
    public static final String MOD_ID = "euphoriaclient";
    public static final Logger LOGGER = LoggerFactory.getLogger("EuphoriaClient");

    @Override
    public void onInitializeClient() {
        EuphoriaSuite.verify(MOD_ID);
        LOGGER.info("[EuphoriaClient] Инициализация клиентского мода");
    }
}
