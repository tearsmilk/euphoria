package com.euphoria.client.screen;

import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.narration.NarrationMessageBuilder;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Кнопка-картинка: рисует PNG-текстуру целиком, без ванильного фона
 * (поэтому прозрачные края текстуры остаются прозрачными). При наведении
 * слегка увеличивается. Наследуемся от {@link ClickableWidget} напрямую,
 * потому что у кнопок на базе PressableWidget фон рисуется в финальном
 * {@code renderWidget} и его не отключить.
 */
public class EuphoriaImageButton extends ClickableWidget {

    private final Identifier texture;
    private final int texW;
    private final int texH;
    private final Runnable onPress;

    public EuphoriaImageButton(int x, int y, int width, int height,
                               Identifier texture, int texW, int texH,
                               Text message, Runnable onPress) {
        super(x, y, width, height, message);
        this.texture = texture;
        this.texW = texW;
        this.texH = texH;
        this.onPress = onPress;
    }

    @Override
    protected void renderWidget(DrawContext context, int mouseX, int mouseY, float delta) {
        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();
        // При наведении/фокусе чуть увеличиваем картинку ("pop"), не сдвигая хитбокс.
        boolean lit = this.isHovered() || this.isFocused();
        int g = lit ? Math.max(2, h / 14) : 0;
        context.drawTexture(RenderPipelines.GUI_TEXTURED, this.texture,
                x - g, y - g, 0.0F, 0.0F, w + g * 2, h + g * 2,
                this.texW, this.texH, this.texW, this.texH, 0xFFFFFFFF);
    }

    @Override
    public void onClick(Click click, boolean doubled) {
        if (this.onPress != null) {
            this.onPress.run();
        }
    }

    @Override
    protected void appendClickableNarrations(NarrationMessageBuilder builder) {
        this.appendDefaultNarrations(builder);
    }
}
