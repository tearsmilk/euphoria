package com.euphoria.client.screen;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;

/**
 * Решает, каким нашим экраном заменить ванильный.
 *
 * <p>Вызывается из {@code MinecraftClientMixin} на входе в
 * {@code MinecraftClient.setScreen}. Наши экраны помечены
 * {@link EuphoriaScreenMarker} и не подменяются повторно.
 */
public final class ScreenReplacer {
    private ScreenReplacer() {
    }

    public static Screen replace(Screen original) {
        if (original == null || original instanceof EuphoriaScreenMarker) {
            return original;
        }

        if (original instanceof InventoryScreen) {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client != null && client.player != null) {
                return new EuphoriaInventoryScreen(client.player);
            }
            return original;
        }

        if (original instanceof GameMenuScreen) {
            return new EuphoriaPauseScreen();
        }

        if (original instanceof TitleScreen) {
            return new EuphoriaTitleScreen();
        }

        return original;
    }
}
