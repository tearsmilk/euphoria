package com.euphoria.client.screen;

import com.euphoria.client.theme.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/**
 * Экран Credits (плейсхолдер). Открывается кнопкой из главного меню.
 * Содержимое заполним позже; пока фон, заголовок и кнопка возврата.
 */
public class EuphoriaCreditsScreen extends Screen implements EuphoriaScreenMarker {

    private final Screen parent;

    public EuphoriaCreditsScreen(Screen parent) {
        super(Text.literal("Credits"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int w = 200;
        int h = 20;
        this.addDrawableChild(ButtonWidget.builder(
                        Text.translatable("gui.back"),
                        b -> {
                            if (this.client != null) {
                                this.client.setScreen(this.parent);
                            }
                        })
                .dimensions(this.width / 2 - w / 2, this.height - 40, w, h).build());
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, this.width, this.height, Theme.BG_TOP, Theme.BG_BOTTOM);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        context.drawCenteredTextWithShadow(this.textRenderer, Text.literal("Credits"),
                this.width / 2, this.height / 3, Theme.ACCENT);
        context.drawCenteredTextWithShadow(this.textRenderer,
                Text.literal("Euphoria - placeholder"),
                this.width / 2, this.height / 3 + 16, Theme.TEXT_MUTED);
    }

    @Override
    public void close() {
        if (this.client != null) {
            this.client.setScreen(this.parent);
        }
    }
}
