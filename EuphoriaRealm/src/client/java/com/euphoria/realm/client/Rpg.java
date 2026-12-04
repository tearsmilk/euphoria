package com.euphoria.realm.client;

import net.minecraft.client.gui.DrawContext;

/**
 * Отрисовка в RPG-стиле: рамки с золотой кромкой и уголками, фигуры
 * квестов с металлической обводкой и камнями.
 */
public final class Rpg {

    // Золото рамок окна.
    public static final int GOLD_LIGHT = 0xFFF2D27E;
    public static final int GOLD = 0xFFC9A24A;
    public static final int GOLD_DARK = 0xFF7A5A1E;
    public static final int OUTLINE = 0xFF0B0610;
    public static final int INNER_LINE = 0xFF2A1A0E;
    public static final int FILL_TOP = 0xF6221532;
    public static final int FILL_BOTTOM = 0xF6130B1E;
    public static final int GEM = 0xFFB06CFF;
    public static final int GEM_LIGHT = 0xFFE8D0FF;

    /** Металл обводки квеста. */
    public record Metal(int light, int mid, int dark) {
    }

    public static final Metal IRON = new Metal(0xFF7A7484, 0xFF4E4858, 0xFF26222E);
    public static final Metal BRONZE = new Metal(0xFFE0A85E, 0xFF9C6A2E, 0xFF4E3214);
    public static final Metal GOLDEN = new Metal(0xFFFBE7A0, 0xFFD4AE52, 0xFF7E5C1C);
    public static final Metal SILVER = new Metal(0xFFFFFFFF, 0xFFD8D2E6, 0xFF8A8098);

    private Rpg() {
    }

    /** Окно: тёмная заливка, золотая скошенная кромка, уголки с камнями. */
    public static void frame(DrawContext c, int x, int y, int w, int h) {
        c.fill(x, y, x + w, y + h, OUTLINE);
        // Кромка 2 px: светлая сверху и слева, тёмная снизу и справа.
        c.fill(x + 1, y + 1, x + w - 1, y + h - 1, GOLD);
        c.fill(x + 1, y + 1, x + w - 1, y + 2, GOLD_LIGHT);
        c.fill(x + 1, y + 1, x + 2, y + h - 1, GOLD_LIGHT);
        c.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, GOLD_DARK);
        c.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, GOLD_DARK);
        c.fill(x + 3, y + 3, x + w - 3, y + h - 3, INNER_LINE);
        c.fillGradient(x + 4, y + 4, x + w - 4, y + h - 4, FILL_TOP, FILL_BOTTOM);
        corner(c, x - 1, y - 1);
        corner(c, x + w - 6, y - 1);
        corner(c, x - 1, y + h - 6);
        corner(c, x + w - 6, y + h - 6);
    }

    /** Маленькая рамка: подсказки, меню. */
    public static void smallFrame(DrawContext c, int x, int y, int w, int h) {
        c.fill(x, y, x + w, y + h, OUTLINE);
        c.fill(x + 1, y + 1, x + w - 1, y + h - 1, GOLD_DARK);
        c.fill(x + 1, y + 1, x + w - 1, y + 2, GOLD);
        c.fillGradient(x + 2, y + 2, x + w - 2, y + h - 2, FILL_TOP, FILL_BOTTOM);
    }

    private static void corner(DrawContext c, int x, int y) {
        c.fill(x, y, x + 7, y + 7, OUTLINE);
        c.fill(x + 1, y + 1, x + 6, y + 6, GOLD);
        c.fill(x + 1, y + 1, x + 6, y + 2, GOLD_LIGHT);
        c.fill(x + 2, y + 2, x + 5, y + 5, GEM);
        c.fill(x + 2, y + 2, x + 3, y + 3, GEM_LIGHT);
    }

    /** Золотой разделитель. */
    public static void hline(DrawContext c, int x1, int x2, int y) {
        c.fill(x1, y, x2, y + 1, GOLD_DARK);
        c.fill(x1, y + 1, x2, y + 2, 0x60000000);
    }

    public static void vline(DrawContext c, int x, int y1, int y2) {
        c.fill(x, y1, x + 1, y2, GOLD_DARK);
        c.fill(x + 1, y1, x + 2, y2, 0x60000000);
    }

    /** Кнопка в стиле книги. */
    public static void button(DrawContext c, int x, int y, int w, int h, boolean hovered, boolean active) {
        c.fill(x, y, x + w, y + h, OUTLINE);
        int top = !active ? 0xFF3A3346 : hovered ? 0xFF8F55D9 : 0xFF6A35B0;
        int bottom = !active ? 0xFF2A2434 : hovered ? 0xFF5E2EA0 : 0xFF45207A;
        c.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, top, bottom);
        c.fill(x + 1, y + 1, x + w - 1, y + 2, active ? GOLD : 0xFF5A5466);
        c.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, 0xFF22103A);
    }

    // ------------------------------------------------------------------ фигуры

    /** Полуширина строки фигуры на смещении dy от центра (строка [dy, dy+1)). */
    private static int halfWidth(String shape, int r, int dy) {
        return switch (shape == null ? "square" : shape) {
            case "circle" -> {
                double yy = dy + 0.5;
                yield (int) Math.round(Math.sqrt(Math.max(0, r * r - yy * yy)));
            }
            case "diamond" -> r - Math.abs(dy < 0 ? dy + 1 : dy);
            default -> r;
        };
    }

    public static void shape(DrawContext c, String shape, int cx, int cy, int r, int color) {
        shapeGradient(c, shape, cx, cy, r, color, color);
    }

    /** Фигура с вертикальным градиентом (построчно). */
    public static void shapeGradient(DrawContext c, String shape, int cx, int cy, int r, int top, int bottom) {
        if (r <= 0) {
            return;
        }
        if (top == bottom && !"circle".equals(shape) && !"diamond".equals(shape)) {
            c.fill(cx - r, cy - r, cx + r, cy + r, top);
            return;
        }
        for (int dy = -r; dy < r; dy++) {
            int half = halfWidth(shape, r, dy);
            if (half <= 0) {
                continue;
            }
            float t = (dy + r) / (float) (2 * r);
            c.fill(cx - half, cy + dy, cx + half, cy + dy + 1, lerp(top, bottom, t));
        }
    }

    /**
     * Узел квеста: тёмный контур, металлическая скошенная обводка,
     * внутренний тёмный ободок, заливка и камни по углам или вершинам.
     */
    public static void node(DrawContext c, String shape, int cx, int cy, int r, Metal metal,
                            int fillTop, int fillBottom, int gem) {
        int rim = Math.max(2, r / 5);
        shape(c, shape, cx, cy, r + 1, OUTLINE);
        shapeGradient(c, shape, cx, cy, r, metal.light(), metal.dark());
        shapeGradient(c, shape, cx, cy, r - 1, metal.mid(), lerp(metal.mid(), metal.dark(), 0.5F));
        shape(c, shape, cx, cy, r - rim, OUTLINE);
        shapeGradient(c, shape, cx, cy, r - rim - 1, fillTop, fillBottom);

        int g = Math.max(2, r / 6);
        String s = shape == null ? "square" : shape;
        switch (s) {
            case "circle", "diamond" -> {
                int d = s.equals("circle") ? r - rim / 2 - 1 : r - rim / 2 - 1;
                stud(c, cx, cy - d, g, metal, gem);
                stud(c, cx, cy + d, g, metal, gem);
                stud(c, cx - d, cy, g, metal, gem);
                stud(c, cx + d, cy, g, metal, gem);
            }
            default -> {
                int d = r - rim / 2 - 1;
                stud(c, cx - d, cy - d, g, metal, gem);
                stud(c, cx + d, cy - d, g, metal, gem);
                stud(c, cx - d, cy + d, g, metal, gem);
                stud(c, cx + d, cy + d, g, metal, gem);
            }
        }
    }

    /** Камень в металлической оправе. */
    private static void stud(DrawContext c, int x, int y, int g, Metal metal, int gem) {
        c.fill(x - g - 1, y - g - 1, x + g + 1, y + g + 1, OUTLINE);
        c.fill(x - g, y - g, x + g, y + g, metal.mid());
        if (g >= 2) {
            c.fill(x - g + 1, y - g + 1, x + g - 1, y + g - 1, gem);
            c.fill(x - g + 1, y - g + 1, x - g + 2, y - g + 2, 0xCCFFFFFF);
        }
    }

    public static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = a >>> 24, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = b >>> 24, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }
}
