package com.euphoria.client.mixin.client;

import com.euphoria.client.EuphoriaClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.sound.SoundCategory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.File;

/**
 * Настройки Euphoria по умолчанию.
 *
 * <p>Применяются только при самом первом запуске, когда ещё нет options.txt.
 * Дальше игрок может менять всё как обычно, его выбор сохраняется.
 * <ul>
 *   <li>язык - русский;</li>
 *   <li>масштаб интерфейса - 5 (если окно меньше, игра сама берёт
 *       максимально возможный);</li>
 *   <li>поле зрения - 110 ("Quake Pro");</li>
 *   <li>громкость музыки - 0.</li>
 * </ul>
 */
@Mixin(GameOptions.class)
public abstract class GameOptionsMixin {

    private static final String DEFAULT_LANGUAGE = "ru_ru";
    private static final int DEFAULT_GUI_SCALE = 5;
    private static final int DEFAULT_FOV = 110;
    private static final double DEFAULT_MUSIC_VOLUME = 0.0;

    @Shadow
    public String language;

    @Shadow
    @Final
    private File optionsFile;

    @Shadow
    public abstract SimpleOption<Integer> getGuiScale();

    @Shadow
    public abstract SimpleOption<Integer> getFov();

    @Shadow
    public abstract SimpleOption<Double> getSoundVolumeOption(SoundCategory category);

    @Inject(method = "<init>", at = @At("TAIL"))
    private void euphoriaclient$firstLaunchDefaults(MinecraftClient client, File optionsDir, CallbackInfo ci) {
        if (this.optionsFile.exists()) {
            return;
        }
        EuphoriaClient.LOGGER.info("[EuphoriaClient] Первый запуск: применяю настройки Euphoria по умолчанию");

        this.language = DEFAULT_LANGUAGE;
        apply("guiScale", () -> this.getGuiScale().setValue(DEFAULT_GUI_SCALE));
        apply("fov", () -> this.getFov().setValue(DEFAULT_FOV));
        apply("music", () -> this.getSoundVolumeOption(SoundCategory.MUSIC).setValue(DEFAULT_MUSIC_VOLUME));
    }

    private static void apply(String name, Runnable action) {
        try {
            action.run();
        } catch (Exception e) {
            EuphoriaClient.LOGGER.warn("[EuphoriaClient] Не удалось задать настройку по умолчанию: {}", name, e);
        }
    }
}
