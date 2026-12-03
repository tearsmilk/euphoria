package com.euphoria.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Проверка целостности сборки Euphoria.
 *
 * <p>Все моды Euphoria работают только вместе. Каждый мод перечисляет в своём
 * fabric.mod.json, в поле {@code custom."euphoria:suite".requires}, остальные
 * моды сборки и сторону, где они обязательны:
 * <ul>
 *   <li>{@code "*"} - везде (клиент и сервер);</li>
 *   <li>{@code "client"} - только в клиенте игры (клиентские моды на сервер не ставятся).</li>
 * </ul>
 * Если хотя бы одного мода нет, запуск прерывается с понятным сообщением.
 *
 * <p>Тот же класс лежит в каждом моде Euphoria. Новому моду достаточно
 * скопировать его, добавить блок {@code euphoria:suite} в fabric.mod.json
 * и вызвать {@link #verify(String)} первой строкой точки входа, а в остальные
 * моды дописать новый id в их {@code requires}.
 */
public final class EuphoriaSuite {

    private EuphoriaSuite() {
    }

    public static void verify(String modId) {
        FabricLoader loader = FabricLoader.getInstance();
        ModContainer self = loader.getModContainer(modId).orElse(null);
        if (self == null || !self.getMetadata().containsCustomValue("euphoria:suite")) {
            return;
        }
        boolean client = loader.getEnvironmentType() == EnvType.CLIENT;
        List<String> missing = new ArrayList<>();
        CustomValue.CvObject suite = self.getMetadata().getCustomValue("euphoria:suite").getAsObject();
        CustomValue requires = suite.get("requires");
        if (requires == null || requires.getType() != CustomValue.CvType.OBJECT) {
            return;
        }
        for (Map.Entry<String, CustomValue> entry : requires.getAsObject()) {
            String side = entry.getValue().getType() == CustomValue.CvType.STRING
                    ? entry.getValue().getAsString() : "*";
            boolean needed = "*".equals(side) || ("client".equals(side) && client) || ("server".equals(side) && !client);
            if (needed && !loader.isModLoaded(entry.getKey())) {
                missing.add(entry.getKey());
            }
        }
        if (!missing.isEmpty()) {
            String name = self.getMetadata().getName();
            throw new IllegalStateException("Сборка Euphoria неполная: мод " + name
                    + " не может работать без " + String.join(", ", missing)
                    + ". Моды Euphoria работают только все вместе, установите недостающие.");
        }
    }
}
