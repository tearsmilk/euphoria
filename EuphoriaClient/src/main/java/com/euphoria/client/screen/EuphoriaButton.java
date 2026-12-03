package com.euphoria.client.screen;

import com.euphoria.client.theme.Theme;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;

/**
 * Крупная фиолетовая кнопка главного меню в "блочном" стиле:
 * тёмная рамка, светлая кромка сверху, тень снизу, градиентная заливка
 * и увеличенный текст. При наведении заливка светлеет.
 *
 * <p>Тип {@code net.minecraft.text.Text} пишется полностью: внутри ButtonWidget
 * есть вложенный класс с тем же именем.
 */
public class EuphoriaButton extends ButtonWidget {

    private final float textScale;

    public EuphoriaButton(int x, int y, int width, int height, net.minecraft.text.Text message, float textScale, PressAction onPress) {
        super(x, y, width, height, message, onPress, DEFAULT_NARRATION_SUPPLIER);
        this.textScale = textScale;
    }

    @Override
    public void drawIcon(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();
        boolean lit = this.active && (this.isHovered() || this.isFocused());

        int top = !this.active ? Theme.BTN_DISABLED : lit ? Theme.BTN_HOVER_TOP : Theme.BTN_TOP;
        int bottom = !this.active ? Theme.BTN_DISABLED : lit ? Theme.BTN_HOVER_BOTTOM : Theme.BTN_BOTTOM;

        // Рамка.
        context.fill(x, y, x + w, y + h, Theme.BTN_BORDER);
        // Заливка.
        context.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, top, bottom);
        // Светлая кромка сверху и тень снизу.
        context.fill(x + 1, y + 1, x + w - 1, y + 2, Theme.BTN_HIGHLIGHT);
        context.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, Theme.BTN_SHADOW);

        TextRenderer tr = MinecraftClient.getInstance().textRenderer;
        int color = this.active ? Theme.BTN_TEXT : Theme.TEXT_MUTED;
        float s = this.textScale;
        context.getMatrices().pushMatrix();
        context.getMatrices().translate(x + w / 2.0F, y + (h - tr.fontHeight * s) / 2.0F + s / 2.0F);
        context.getMatrices().scale(s, s);
        context.drawCenteredTextWithShadow(tr, this.getMessage(), 0, 0, color);
        context.getMatrices().popMatrix();
    }
}
