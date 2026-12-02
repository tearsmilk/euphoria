package com.euphoria.client.screen;

import com.euphoria.client.theme.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * Собственное меню паузы, заменяющее ванильный {@code GameMenuScreen}.
 *
 * <p>Плейсхолдер: затемнение своим цветом и базовые кнопки
 * (продолжить, настройки, выход в меню).
 */
public class EuphoriaPauseScreen extends Screen implements EuphoriaScreenMarker {

    public EuphoriaPauseScreen() {
        super(Text.translatable("menu.game"));
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        int w = Layout.width(this.width, 200);
        int h = 20;
        int gap = 24;
        int y = top();

        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("menu.returnToGame"),
                        b -> {
                            if (this.client != null) {
                                this.client.setScreen(null);
                            }
                        })
                .dimensions(cx - w / 2, y, w, h).build());

        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("menu.options"),
                        b -> {
                            if (this.client != null) {
                                this.client.setScreen(new OptionsScreen(this, this.client.options));
                            }
                        })
                .dimensions(cx - w / 2, y + gap, w, h).build());

        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("menu.returnToMenu"),
                        b -> this.disconnectToTitle())
                .dimensions(cx - w / 2, y + gap * 2, w, h).build());
    }

    /** Верх блока из трёх кнопок, блок отцентрован по вертикали. */
    private int top() {
        int block = 24 * 2 + 20;
        return Math.max(28, (this.height - block) / 2);
    }

    private void disconnectToTitle() {
        if (this.client == null) {
            return;
        }
        // 1.21.11: disconnect(Screen экран-после-отключения, boolean transferring).
        // Клиент сам выгружает мир и сохраняет одиночную игру. Передаём наш
        // TitleScreen (миксин подменит его на EuphoriaTitleScreen).
        this.client.disconnect(new TitleScreen(), false);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, this.width, this.height, Theme.OVERLAY_TOP, Theme.OVERLAY_BOTTOM);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.translatable("menu.euphoriaclient.paused"),
                this.width / 2, top() - 16, Theme.ACCENT);
    }

    @Override
    public boolean shouldPause() {
        return true;
    }
}
