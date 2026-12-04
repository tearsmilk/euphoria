package com.euphoria.client.screen;

import com.euphoria.client.EuphoriaClient;
import com.euphoria.client.theme.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.resource.DataConfiguration;
import net.minecraft.text.Text;
import net.minecraft.world.Difficulty;
import net.minecraft.world.GameMode;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPresets;
import net.minecraft.world.level.LevelInfo;
import net.minecraft.world.level.storage.LevelStorage;
import net.minecraft.world.rule.GameRules;

import java.util.HashSet;
import java.util.Set;

/**
 * Упрощённый экран создания мира: выбор режима игры (выживание либо
 * креатив с читами) и кнопка "Создать". Больше ничего - имя, сид и прочее
 * берутся по умолчанию. Заменяет собой ванильный мастер создания мира.
 */
public class EuphoriaCreateWorldScreen extends Screen implements EuphoriaScreenMarker {

    private final Screen parent;
    private boolean creative = false;

    public EuphoriaCreateWorldScreen(Screen parent) {
        super(Text.literal("Новый мир"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int w = Layout.width(this.width, 220);
        int h = 24;
        int gap = 8;
        int top = Math.max(50, this.height / 2 - (h * 3 + gap * 2 + 24) / 2);

        // Выбор режима: две кнопки-переключателя.
        this.addDrawableChild(new EuphoriaButton(cx - w / 2, top, w, h,
                Text.literal((this.creative ? "○ " : "● ") + "Выживание"), 1.25F, b -> {
                    this.creative = false;
                    this.clearAndInit();
                }));

        this.addDrawableChild(new EuphoriaButton(cx - w / 2, top + (h + gap), w, h,
                Text.literal((this.creative ? "● " : "○ ") + "Креатив + читы"), 1.25F, b -> {
                    this.creative = true;
                    this.clearAndInit();
                }));

        // Создать.
        this.addDrawableChild(new EuphoriaButton(cx - w / 2, top + (h + gap) * 2 + 16, w, h,
                Text.literal("Создать"), 1.5F, b -> createWorld()));

        // Назад.
        this.addDrawableChild(new EuphoriaButton(cx - w / 2, top + (h + gap) * 3 + 16, w, 20,
                Text.translatable("gui.back"), 1.0F, b -> {
                    if (this.client != null) {
                        this.client.setScreen(this.parent);
                    }
                }));
    }

    private void createWorld() {
        if (this.client == null) {
            return;
        }
        GameMode mode = this.creative ? GameMode.CREATIVE : GameMode.SURVIVAL;
        boolean cheats = this.creative;
        String dirName = uniqueDirName("Euphoria");

        DataConfiguration data = DataConfiguration.SAFE_MODE;
        GameRules rules = new GameRules(data.enabledFeatures());
        LevelInfo info = new LevelInfo("Мир Euphoria", mode, false, Difficulty.NORMAL, cheats, rules, data);
        GeneratorOptions generator = new GeneratorOptions(GeneratorOptions.getRandomSeed(), true, false);

        try {
            this.client.createIntegratedServerLoader().createAndStart(
                    dirName,
                    info,
                    generator,
                    lookup -> lookup.getOrThrow(RegistryKeys.WORLD_PRESET)
                            .getOrThrow(WorldPresets.DEFAULT)
                            .value()
                            .createDimensionsRegistryHolder(),
                    new EuphoriaTitleScreen());
        } catch (Exception e) {
            EuphoriaClient.LOGGER.error("[EuphoriaClient] Не удалось создать мир", e);
        }
    }

    /** Свободное имя папки сохранения: Euphoria, Euphoria-2, Euphoria-3... */
    private String uniqueDirName(String base) {
        Set<String> existing = new HashSet<>();
        try {
            for (LevelStorage.LevelSave save : this.client.getLevelStorage().getLevelList().levels()) {
                existing.add(save.getRootPath());
            }
        } catch (Exception ignored) {
        }
        String name = base;
        int i = 2;
        while (existing.contains(name)) {
            name = base + "-" + i++;
        }
        return name;
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, this.width, this.height, Theme.BG_TOP, Theme.BG_BOTTOM);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Новый мир"),
                this.width / 2, Math.max(24, this.height / 2 - 80), Theme.ACCENT);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Выберите режим игры"),
                this.width / 2, Math.max(38, this.height / 2 - 66), Theme.TEXT_MUTED);
    }

    @Override
    public void close() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }
}
