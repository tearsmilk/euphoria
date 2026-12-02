package com.euphoria.client.screen;

import com.euphoria.client.theme.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/**
 * Собственное главное меню, заменяющее ванильный {@code TitleScreen}.
 *
 * <p>Экран намеренно пустой: только фон, без кнопок, логотипа, версии и
 * копирайта. Чистый холст под будущий дизайн.
 *
 * <p>Чтобы не остаться без входа в игру, оставлены скрытые (невидимые на
 * экране) горячие клавиши:
 * <ul>
 *   <li>Enter - одиночная игра (выбор мира)</li>
 *   <li>M - сетевая игра</li>
 *   <li>O - настройки</li>
 *   <li>Q - выход из игры</li>
 * </ul>
 * Их легко убрать, когда появится свой UI.
 */
public class EuphoriaTitleScreen extends Screen implements EuphoriaScreenMarker {

    public EuphoriaTitleScreen() {
        super(Text.translatable("menu.euphoriaclient.title"));
    }

    @Override
    protected void init() {
        // Пусто: никаких виджетов на экране.
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, this.width, this.height, Theme.BG_TOP, Theme.BG_BOTTOM);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        // Только фон, ничего больше.
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.client != null) {
            switch (keyCode) {
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                    this.client.setScreen(new SelectWorldScreen(this));
                    return true;
                }
                case GLFW.GLFW_KEY_M -> {
                    this.client.setScreen(new MultiplayerScreen(this));
                    return true;
                }
                case GLFW.GLFW_KEY_O -> {
                    this.client.setScreen(new OptionsScreen(this, this.client.options));
                    return true;
                }
                case GLFW.GLFW_KEY_Q -> {
                    this.client.scheduleStop();
                    return true;
                }
                default -> {
                    // другие клавиши - по умолчанию
                }
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
