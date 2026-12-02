package com.euphoria.client.screen;

import com.euphoria.client.theme.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * Собственное главное меню, заменяющее ванильный {@code TitleScreen}.
 *
 * <p>Пока это нейтральный плейсхолдер: градиентный фон и базовый набор
 * кнопок. Переходы ведут на ванильные экраны (одиночная игра, сеть,
 * настройки), которые при желании тоже можно заменить позже.
 */
public class EuphoriaTitleScreen extends Screen implements EuphoriaScreenMarker {

    public EuphoriaTitleScreen() {
        super(Text.translatable("menu.euphoriaclient.title"));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int y = this.height / 4 + 48;
        int w = 200;
        int h = 20;
        int gap = 24;

        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("menu.singleplayer"),
                        b -> {
                            if (this.client != null) {
                                this.client.setScreen(new SelectWorldScreen(this));
                            }
                        })
                .dimensions(cx - w / 2, y, w, h).build());

        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("menu.multiplayer"),
                        b -> {
                            if (this.client != null) {
                                this.client.setScreen(new MultiplayerScreen(this));
                            }
                        })
                .dimensions(cx - w / 2, y + gap, w, h).build());

        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("menu.options"),
                        b -> {
                            if (this.client != null) {
                                this.client.setScreen(new OptionsScreen(this, this.client.options));
                            }
                        })
                .dimensions(cx - w / 2, y + gap * 2, w, h).build());

        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("menu.quit"),
                        b -> {
                            if (this.client != null) {
                                this.client.scheduleStop();
                            }
                        })
                .dimensions(cx - w / 2, y + gap * 3, w, h).build());
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, this.width, this.height, Theme.BG_TOP, Theme.BG_BOTTOM);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable("menu.euphoriaclient.title"),
                this.width / 2, this.height / 4, Theme.ACCENT);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable("menu.euphoriaclient.subtitle"),
                this.width / 2, this.height / 4 + 16, Theme.TEXT_MUTED);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
