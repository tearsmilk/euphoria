package com.euphoria.client.screen;

import com.euphoria.client.EuphoriaClient;
import com.euphoria.client.theme.Theme;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Экран Credits. Открывается кнопкой из главного меню.
 *
 * <p>Сверху - ванильная строка копирайта Mojang. Ниже - прокручиваемый список
 * сторонних модов и их авторов. Список берётся из редактируемого файла
 * {@code assets/euphoriaclient/credits.json} (блок "mods": [{name, authors}]).
 *
 * <p>Прокрутка - кнопками со стрелками (колесо мыши добавим позже: в 1.21.11
 * сигнатуры ввода изменились, не хочу гадать).
 */
public class EuphoriaCreditsScreen extends Screen implements EuphoriaScreenMarker {

    private static final String COPYRIGHT = "Copyright Mojang AB. Do not distribute!";

    private final Screen parent;
    private final List<ModEntry> entries = new ArrayList<>();

    private int listTop;
    private int listBottom;
    private int lineHeight;
    private int entryHeight;
    private int scrollPx;
    private int panelHalf;

    public EuphoriaCreditsScreen(Screen parent) {
        super(Text.literal("Credits"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (this.entries.isEmpty()) {
            this.entries.addAll(loadEntries());
        }

        this.lineHeight = this.textRenderer.fontHeight + 2;
        this.entryHeight = this.lineHeight * 2 + 6;
        this.listTop = 44;
        this.listBottom = this.height - 40;
        // Ширина списка подстраивается под масштаб интерфейса: справа от него
        // должны поместиться кнопки прокрутки.
        this.panelHalf = Math.min(200, (this.width - 64) / 2);
        int arrowX = this.width / 2 + this.panelHalf + 4;
        int backW = Layout.width(this.width, 200);

        int step = Math.max(this.entryHeight, (this.listBottom - this.listTop) / 2);

        this.addDrawableChild(ButtonWidget.builder(Text.literal("▲"),
                        b -> scrollBy(-step))
                .dimensions(arrowX, this.listTop, 20, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.literal("▼"),
                        b -> scrollBy(step))
                .dimensions(arrowX, this.listBottom - 20, 20, 20).build());

        this.addDrawableChild(ButtonWidget.builder(Text.translatable("gui.back"),
                        b -> close())
                .dimensions(this.width / 2 - backW / 2, this.height - 30, backW, 20).build());

        clampScroll();
    }

    private void scrollBy(int delta) {
        this.scrollPx += delta;
        clampScroll();
    }

    private void clampScroll() {
        int visible = this.listBottom - this.listTop;
        int total = this.entries.size() * this.entryHeight;
        int max = Math.max(0, total - visible);
        if (this.scrollPx < 0) {
            this.scrollPx = 0;
        } else if (this.scrollPx > max) {
            this.scrollPx = max;
        }
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, this.width, this.height, Theme.BG_TOP, Theme.BG_BOTTOM);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Credits"),
                this.width / 2, 16, Theme.ACCENT);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal(COPYRIGHT),
                this.width / 2, 30, Theme.TEXT_MUTED);

        int left = this.width / 2 - this.panelHalf;
        int right = this.width / 2 + this.panelHalf;
        context.enableScissor(left, this.listTop, right, this.listBottom);
        int y = this.listTop - this.scrollPx;
        if (this.entries.isEmpty()) {
            context.drawCenteredTextWithShadow(this.textRenderer,
                    Text.literal("Список пуст"), this.width / 2, y, Theme.TEXT_MUTED);
        } else {
            for (ModEntry entry : this.entries) {
                context.drawCenteredTextWithShadow(this.textRenderer,
                        Text.literal(entry.name()), this.width / 2, y, Theme.TEXT);
                context.drawCenteredTextWithShadow(this.textRenderer,
                        Text.literal(entry.authors()), this.width / 2, y + this.lineHeight, Theme.TEXT_MUTED);
                y += this.entryHeight;
            }
        }
        context.disableScissor();
    }

    @Override
    public void close() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }

    private static List<ModEntry> loadEntries() {
        List<ModEntry> result = new ArrayList<>();
        try (InputStream is = EuphoriaCreditsScreen.class.getResourceAsStream("/assets/euphoriaclient/credits.json")) {
            if (is == null) {
                return result;
            }
            try (InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                JsonArray mods = root.getAsJsonArray("mods");
                if (mods != null) {
                    for (JsonElement element : mods) {
                        JsonObject mod = element.getAsJsonObject();
                        String name = mod.has("name") ? mod.get("name").getAsString() : "?";
                        String authors = mod.has("authors") ? mod.get("authors").getAsString() : "";
                        result.add(new ModEntry(name, authors));
                    }
                }
            }
        } catch (Exception e) {
            EuphoriaClient.LOGGER.warn("[EuphoriaClient] Не удалось прочитать credits.json", e);
        }
        return result;
    }

    private record ModEntry(String name, String authors) {
    }
}
