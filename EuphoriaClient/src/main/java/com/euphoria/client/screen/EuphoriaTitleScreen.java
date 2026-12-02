package com.euphoria.client.screen;

import com.euphoria.client.theme.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * Собственное главное меню, заменяющее ванильный {@code TitleScreen}.
 *
 * <p>Экран почти пустой: фон и одна кнопка Credits в левом нижнем углу.
 * Остальной UI добавим по мере дизайна.
 */
public class EuphoriaTitleScreen extends Screen implements EuphoriaScreenMarker {

    public EuphoriaTitleScreen() {
        super(Text.translatable("menu.euphoriaclient.title"));
    }

    @Override
    protected void init() {
        int w = 80;
        int h = 20;
        int margin = 8;
        this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Credits"),
                        b -> {
                            if (this.client != null) {
                                this.client.setScreen(new EuphoriaCreditsScreen(this));
                            }
                        })
                .dimensions(margin, this.height - h - margin, w, h).build());
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, this.width, this.height, Theme.BG_TOP, Theme.BG_BOTTOM);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
