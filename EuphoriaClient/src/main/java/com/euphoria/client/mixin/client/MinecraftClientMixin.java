package com.euphoria.client.mixin.client;

import com.euphoria.client.screen.ScreenReplacer;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Перехватывает открытие любого экрана и подставляет наш аналог,
 * если для ванильного экрана есть замена.
 */
@Mixin(MinecraftClient.class)
public class MinecraftClientMixin {

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen euphoriaclient$replaceScreen(Screen screen) {
        return ScreenReplacer.replace(screen);
    }
}
