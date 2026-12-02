package com.euphoria.client.screen;

import com.euphoria.client.theme.Theme;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.entity.player.PlayerEntity;

/**
 * Инвентарь игрока с нашим оформлением.
 *
 * <p>Пока наследуем ванильный {@code InventoryScreen}, чтобы сохранить всю
 * логику слотов, крафта и книги рецептов, и заменяем только затемнение фона
 * на наш цвет. Полную замену текстуры окна инвентаря добавим следующим шагом
 * (после утверждения стиля).
 */
public class EuphoriaInventoryScreen extends InventoryScreen implements EuphoriaScreenMarker {

    public EuphoriaInventoryScreen(PlayerEntity player) {
        super(player);
    }

    @Override
    public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fillGradient(0, 0, this.width, this.height, Theme.OVERLAY_TOP, Theme.OVERLAY_BOTTOM);
    }
}
