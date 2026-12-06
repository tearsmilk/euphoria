package com.euphoria.client.screen;

/**
 * Общие правила вёрстки экранов под любой масштаб интерфейса.
 *
 * <p>Все размеры экранов считаются в масштабированных координатах. При самом
 * крупном масштабе игра гарантирует минимум 320x240, поэтому кнопки не должны
 * быть шире экрана и не должны вылезать за его край.
 */
public final class Layout {
    private Layout() {
    }

    /** Минимальный отступ от края экрана. */
    public static final int EDGE = 8;

    /** Ширина кнопки: желаемая, но не шире экрана минус отступы. */
    public static int width(int screenWidth, int preferred) {
        return Math.max(60, Math.min(preferred, screenWidth - EDGE * 2));
    }

    /** Отступ слева для блока кнопок у левого края: больше на широких экранах. */
    public static int margin(int screenWidth) {
        return Math.max(EDGE, Math.min(32, screenWidth / 20));
    }
}
