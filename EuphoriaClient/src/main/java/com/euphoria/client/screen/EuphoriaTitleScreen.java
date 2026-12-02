package com.euphoria.client.screen;

import com.euphoria.client.EuphoriaClient;
import com.euphoria.client.theme.Theme;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.level.storage.LevelStorage;

import java.util.ArrayList;
import java.util.List;

/**
 * Собственное главное меню, заменяющее ванильный {@code TitleScreen}.
 *
 * <p>Два состояния на одном экране:
 * <ul>
 *   <li>главное - фон, кнопки "Играть" и "Настройки" слева по центру по вертикали,
 *       кнопка Credits в правом нижнем углу;</li>
 *   <li>мини-меню "Играть" - до трёх слотов миров: существующие миры можно
 *       продолжить, пустые слоты открывают создание мира.</li>
 * </ul>
 */
public class EuphoriaTitleScreen extends Screen implements EuphoriaScreenMarker {

    private static final int SLOTS = 3;

    /** Фон главного меню: assets/euphoriaclient/textures/gui/title_background.png. */
    private static final Identifier BACKGROUND =
            Identifier.of(EuphoriaClient.MOD_ID, "textures/gui/title_background.png");
    private static final int BG_WIDTH = 1920;
    private static final int BG_HEIGHT = 1080;

    private boolean playMenuOpen = false;

    public EuphoriaTitleScreen() {
        super(Text.translatable("menu.euphoriaclient.title"));
    }

    @Override
    protected void init() {
        if (this.playMenuOpen) {
            initPlayMenu();
        } else {
            initMainMenu();
        }
    }

    private void initMainMenu() {
        int left = Layout.margin(this.width);
        int w = Layout.width(this.width, 160);
        int h = 20;
        int gap = 4;
        // Блок из двух кнопок, отцентрованный по вертикали у левого края.
        int top = this.height / 2 - (h * 2 + gap) / 2;

        this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Играть"),
                        b -> {
                            this.playMenuOpen = true;
                            this.clearAndInit();
                        })
                .dimensions(left, top, w, h).build());

        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("menu.options"),
                        b -> {
                            if (this.client != null) {
                                this.client.setScreen(new OptionsScreen(this, this.client.options));
                            }
                        })
                .dimensions(left, top + h + gap, w, h).build());

        this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Credits"),
                        b -> {
                            if (this.client != null) {
                                this.client.setScreen(new EuphoriaCreditsScreen(this));
                            }
                        })
                .dimensions(this.width - 80 - 8, this.height - h - 8, 80, h).build());
    }

    private void initPlayMenu() {
        int cx = this.width / 2;
        int w = Layout.width(this.width, 220);
        int h = 20;
        int gap = 24;
        // Блок: SLOTS слотов + отступ + "Назад", центрируем по вертикали,
        // оставляя сверху место под заголовок "Миры".
        int top = playMenuTop();

        List<String> worlds = loadWorldNames();

        for (int i = 0; i < SLOTS; i++) {
            int y = top + i * gap;
            if (i < worlds.size()) {
                String name = worlds.get(i);
                this.addDrawableChild(ButtonWidget.builder(
                                Text.literal("Играть: " + name),
                                b -> playWorld(name))
                        .dimensions(cx - w / 2, y, w, h).build());
            } else {
                this.addDrawableChild(ButtonWidget.builder(
                                Text.literal("Слот " + (i + 1) + ": создать мир"),
                                b -> openWorldScreen())
                        .dimensions(cx - w / 2, y, w, h).build());
            }
        }

        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("gui.back"),
                        b -> {
                            this.playMenuOpen = false;
                            this.clearAndInit();
                        })
                .dimensions(cx - w / 2, top + SLOTS * gap + 10, w, h).build());
    }

    private Boolean backgroundPresent;

    private boolean hasBackground() {
        if (this.backgroundPresent == null) {
            this.backgroundPresent = this.client != null
                    && this.client.getResourceManager().getResource(BACKGROUND).isPresent();
        }
        return this.backgroundPresent;
    }

    private int playMenuTop() {
        int block = SLOTS * 24 + 10 + 20;
        return Math.max(28, (this.height - block) / 2);
    }

    private List<String> loadWorldNames() {
        List<String> names = new ArrayList<>();
        if (this.client == null) {
            return names;
        }
        try {
            LevelStorage.LevelList list = this.client.getLevelStorage().getLevelList();
            for (LevelStorage.LevelSave save : list.levels()) {
                names.add(save.getRootPath());
                if (names.size() >= SLOTS) {
                    break;
                }
            }
        } catch (Exception e) {
            EuphoriaClient.LOGGER.warn("[EuphoriaClient] Не удалось прочитать список миров", e);
        }
        return names;
    }

    private void playWorld(String name) {
        if (this.client != null) {
            this.client.createIntegratedServerLoader().start(name, () -> this.client.setScreen(this));
        }
    }

    private void openWorldScreen() {
        if (this.client != null) {
            // Создание мира в 1.21.11 идёт через полноценный экран выбора/создания
            // миров (там корректный для версии мастер генерации).
            this.client.setScreen(new SelectWorldScreen(this));
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        if (!hasBackground()) {
            // Картинки нет в ресурсах - запасной вариант, градиент.
            context.fillGradient(0, 0, this.width, this.height, Theme.BG_TOP, Theme.BG_BOTTOM);
            return;
        }
        // Картинка растягивается "по заполнению" (cover): закрывает весь экран
        // при любом соотношении сторон и масштабе интерфейса, лишнее по краям
        // обрезается симметрично.
        float scale = Math.max((float) this.width / BG_WIDTH, (float) this.height / BG_HEIGHT);
        int regionW = Math.round(this.width / scale);
        int regionH = Math.round(this.height / scale);
        float u = (BG_WIDTH - regionW) / 2.0F;
        float v = (BG_HEIGHT - regionH) / 2.0F;
        context.drawTexture(RenderPipelines.GUI_TEXTURED, BACKGROUND, 0, 0, u, v,
                this.width, this.height, regionW, regionH, BG_WIDTH, BG_HEIGHT, 0xFFFFFFFF);

        if (this.playMenuOpen) {
            // Под мини-меню миров - лёгкое затемнение, чтобы читались кнопки.
            context.fillGradient(0, 0, this.width, this.height, Theme.OVERLAY_TOP, Theme.OVERLAY_BOTTOM);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        if (this.playMenuOpen) {
            context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Миры"),
                    this.width / 2, playMenuTop() - 14, Theme.ACCENT);
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
