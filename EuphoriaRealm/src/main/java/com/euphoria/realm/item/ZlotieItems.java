package com.euphoria.realm.item;

import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.util.Rarity;

/**
 * Предметы EuphoriaRealm. Пока один — злоты.
 *
 * <p>Злоты ({@code euphoria:zlotie}) — внутренняя валюта Euphoria, которую
 * игрок получает за выполнение квестов (вместо опыта). Регистрируется в
 * пространстве имён {@code euphoria}, как и остальной контент сборки.
 */
public final class ZlotieItems {

    public static final Identifier ZLOTIE_ID = Identifier.of("euphoria", "zlotie");
    public static final RegistryKey<Item> ZLOTIE_KEY = RegistryKey.of(RegistryKeys.ITEM, ZLOTIE_ID);
    public static final Item ZLOTIE = new Item(new Item.Settings()
            .registryKey(ZLOTIE_KEY)
            .maxCount(64)
            .rarity(Rarity.UNCOMMON));

    private ZlotieItems() {
    }

    /** Вызывается при инициализации мода (общий код клиента и сервера). */
    public static void register() {
        Registry.register(Registries.ITEM, ZLOTIE_KEY, ZLOTIE);
    }
}
