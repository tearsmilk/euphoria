package com.euphoria.client.screen;

import com.euphoria.client.EuphoriaClient;
import com.euphoria.client.theme.Theme;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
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
 *   <li>главное - фон, логотип слева сверху, под ним фиолетовые кнопки
 *       "Начать", "Сетевая игра", "Настройки"; Credits в правом нижнем углу;</li>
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

    // Кнопки-картинки главного меню (assets/euphoriaclient/textures/gui/buttons/).
    private static final int BTN_W = 1956;
    private static final int BTN_H = 463;
    private static final float BUTTON_ASPECT = (float) BTN_H / BTN_W;
    private static final Identifier BTN_PLAY =
            Identifier.of(EuphoriaClient.MOD_ID, "textures/gui/buttons/button_play.png");
    private static final Identifier BTN_MULTIPLAYER =
            Identifier.of(EuphoriaClient.MOD_ID, "textures/gui/buttons/button_multiplayer.png");
    private static final Identifier BTN_SETTINGS =
            Identifier.of(EuphoriaClient.MOD_ID, "textures/gui/buttons/button_settings.png");
    private static final Identifier BTN_QUIT =
            Identifier.of(EuphoriaClient.MOD_ID, "textures/gui/buttons/button_quit.png");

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
        MainLayout l = mainLayout();
        int step = l.buttonH + l.gap;

        // Кнопки-картинки сверху вниз: Начать играть, Сетевая игра, Настройки, Выйти.
        this.addDrawableChild(new EuphoriaImageButton(l.left, l.buttonsTop, l.buttonW, l.buttonH,
                BTN_PLAY, BTN_W, BTN_H, Text.literal("Начать играть"), () -> {
                    this.playMenuOpen = true;
                    this.clearAndInit();
                }));

        this.addDrawableChild(new EuphoriaImageButton(l.left, l.buttonsTop + step, l.buttonW, l.buttonH,
                BTN_MULTIPLAYER, BTN_W, BTN_H, Text.literal("Сетевая игра"), () -> {
                    if (this.client != null) {
                        this.client.setScreen(new MultiplayerScreen(this));
                    }
                }));

        this.addDrawableChild(new EuphoriaImageButton(l.left, l.buttonsTop + step * 2, l.buttonW, l.buttonH,
                BTN_SETTINGS, BTN_W, BTN_H, Text.literal("Настройки"), () -> {
                    if (this.client != null) {
                        this.client.setScreen(new OptionsScreen(this, this.client.options));
                    }
                }));

        this.addDrawableChild(new EuphoriaImageButton(l.left, l.buttonsTop + step * 3, l.buttonW, l.buttonH,
                BTN_QUIT, BTN_W, BTN_H, Text.literal("Выйти из игры"), () -> {
                    if (this.client != null) {
                        this.client.scheduleStop();
                    }
                }));

        int cw = 70;
        int ch = 18;
        this.addDrawableChild(new EuphoriaButton(this.width - cw - Layout.EDGE, this.height - ch - Layout.EDGE, cw, ch,
                Text.literal("Credits"), 1.0F, b -> {
                    if (this.client != null) {
                        this.client.setScreen(new EuphoriaCreditsScreen(this));
                    }
                }));
    }

    /**
     * Раскладка главного меню: логотип в левом верхнем углу, под ним столбик
     * из трёх крупных кнопок. Размеры подстраиваются под масштаб интерфейса,
     * чтобы всё помещалось даже в минимальные 320x240.
     */
    private MainLayout mainLayout() {
        MainLayout l = new MainLayout();
        boolean compact = this.height < 300;
        l.left = Layout.margin(this.width);
        l.logoTop = Math.max(Layout.EDGE, this.height / 14);
        l.logoH = Math.max(28, Math.min(64, this.height / 5));
        // Логотип не шире экрана: при нехватке места уменьшаем его целиком.
        l.logoW = Math.round(l.logoH * (float) LOGO_WIDTH / LOGO_HEIGHT);
        int maxLogoW = this.width - l.left - Layout.EDGE;
        if (l.logoW > maxLogoW) {
            l.logoW = maxLogoW;
            l.logoH = Math.round(l.logoW * (float) LOGO_HEIGHT / LOGO_WIDTH);
        }
        // Значок версии - по центру под логотипом, слегка заходит на него.
        l.versionH = Math.round(l.logoH * 0.55F);
        l.versionW = Math.round(l.versionH * (float) VERSION_WIDTH / VERSION_HEIGHT);
        l.versionTop = l.logoTop + l.logoH - Math.round(l.versionH * 0.2F);
        l.gap = compact ? 1 : 2;
        l.textScale = 1.0F; // не используется для кнопок-картинок
        l.buttonsTop = l.versionTop + l.versionH + Math.max(8, this.height / 22);
        // Четыре кнопки-картинки столбиком: ширина ограничена и экраном, и
        // доступной высотой (сохраняем пропорции исходной картинки).
        int maxW = Layout.width(this.width, compact ? 150 : 200);
        int avail = this.height - l.buttonsTop - Layout.EDGE;
        int slotH = Math.max(14, avail / 4);
        int hByHeight = Math.max(10, slotH - l.gap);
        int wByHeight = Math.round(hByHeight / BUTTON_ASPECT);
        l.buttonW = Math.min(maxW, wByHeight);
        l.buttonH = Math.max(1, Math.round(l.buttonW * BUTTON_ASPECT));
        return l;
    }

    private static final class MainLayout {
        int left;
        int logoTop;
        int logoH;
        int logoW;
        int versionTop;
        int versionH;
        int versionW;
        int buttonsTop;
        int buttonW;
        int buttonH;
        int gap;
        float textScale;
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
                this.addDrawableChild(new EuphoriaButton(cx - w / 2, y, w, h,
                        Text.literal("Играть: " + name), 1.0F, b -> playWorld(name)));
            } else {
                this.addDrawableChild(new EuphoriaButton(cx - w / 2, y, w, h,
                        Text.literal("Слот " + (i + 1) + ": создать мир"), 1.0F, b -> openWorldScreen()));
            }
        }

        this.addDrawableChild(new EuphoriaButton(cx - w / 2, top + SLOTS * gap + 10, w, h,
                Text.translatable("gui.back"), 1.0F, b -> {
                    this.playMenuOpen = false;
                    this.clearAndInit();
                }));
    }

    private Boolean backgroundPresent;

    private boolean hasBackground() {
        if (this.backgroundPresent == null) {
            this.backgroundPresent = this.client != null
                    && this.client.getResourceManager().getResource(BACKGROUND).isPresent();
        }
        return this.backgroundPresent;
    }

    /** Логотип-название: assets/euphoriaclient/textures/gui/logo.png. */
    private static final Identifier LOGO =
            Identifier.of(EuphoriaClient.MOD_ID, "textures/gui/logo.png");
    private static final int LOGO_WIDTH = 1000;
    private static final int LOGO_HEIGHT = 200;

    /** Значок версии под логотипом: assets/euphoriaclient/textures/gui/version.png. */
    private static final Identifier VERSION =
            Identifier.of(EuphoriaClient.MOD_ID, "textures/gui/version.png");
    private static final int VERSION_WIDTH = 400;
    private static final int VERSION_HEIGHT = 245;

    private void renderLogo(DrawContext context) {
        MainLayout l = mainLayout();
        if (hasResource(LOGO)) {
            context.drawTexture(RenderPipelines.GUI_TEXTURED, LOGO, l.left, l.logoTop, 0.0F, 0.0F,
                    l.logoW, l.logoH, LOGO_WIDTH, LOGO_HEIGHT, LOGO_WIDTH, LOGO_HEIGHT, 0xFFFFFFFF);
            if (hasResource(VERSION)) {
                int vx = l.left + (l.logoW - l.versionW) / 2;
                context.drawTexture(RenderPipelines.GUI_TEXTURED, VERSION, vx, l.versionTop, 0.0F, 0.0F,
                        l.versionW, l.versionH, VERSION_WIDTH, VERSION_HEIGHT, VERSION_WIDTH, VERSION_HEIGHT, 0xFFFFFFFF);
            }
            return;
        }
        // Запасной вариант, пока нет картинки: крупная надпись.
        float s = l.logoH / (float) this.textRenderer.fontHeight * 0.6F;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(l.left, l.logoTop + (l.logoH - this.textRenderer.fontHeight * s) / 2.0F);
        context.getMatrices().scale(s, s);
        context.drawTextWithShadow(this.textRenderer, Text.literal("EUPHORIA"), 0, 0, Theme.LOGO);
        context.getMatrices().popMatrix();
    }

    /** Проверка наличия текстуры, с кэшем: вызывается каждый кадр. */
    private final java.util.Map<Identifier, Boolean> resourceCache = new java.util.HashMap<>();

    private boolean hasResource(Identifier id) {
        return this.resourceCache.computeIfAbsent(id, key ->
                this.client != null && this.client.getResourceManager().getResource(key).isPresent());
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
            // Свой упрощённый экран: только выбор режима игры и кнопка "Создать".
            this.client.setScreen(new EuphoriaCreateWorldScreen(this));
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
        if (!this.playMenuOpen) {
            renderLogo(context);
        }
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
