#!/usr/bin/env python3
"""Генератор PNG-кнопок главного меню Euphoria (пиксель-арт, фиолетовая гамма).

Рисуем кнопку в низком «логическом» разрешении 128x32 и увеличиваем x4
ближайшим соседом (NEAREST) - пиксели получаются чёткие, без сглаживания,
а геометрия, обводка и палитра идентичны у всех кнопок. Текст - GNU Unifont
(битмап-шрифт с кириллицей), рендерится в 1-битном режиме без сглаживания.

Запуск: python3 tools/menu_buttons/build_buttons.py [выходная_папка]
Нужен Pillow.
"""
import os
import sys
from PIL import Image, ImageDraw, ImageFont

OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.abspath(__file__))
FONT_PATH = "/usr/share/fonts/opentype/unifont/unifont.otf"

SCALE = 4
W, H = 128, 32  # логический размер -> 512x128 после x4

# Палитра (RGB).
HL     = (216, 180, 254)  # D8B4FE светлые блики
TOP    = (168,  85, 247)  # A855F7 верхняя поверхность
MAIN   = (147,  51, 234)  # 9333EA основной
BOT    = (126,  34, 206)  # 7E22CE нижняя часть
EDGE   = ( 88,  28, 135)  # 581C87 объёмные грани
BORDER = ( 33,  13,  53)  # 210D35 тёмная обводка
WHITE  = (255, 255, 255)

BUTTONS = [
    ("button_play.png",     "НАЧАТЬ ИГРАТЬ"),
    ("button_multiplayer.png", "СЕТЕВАЯ ИГРА"),
    ("button_settings.png", "НАСТРОЙКИ"),
    ("button_quit.png",     "ВЫЙТИ ИЗ ИГРЫ"),
]

# Декоративные пиксели на поверхности (над и под строкой текста).
DECO = [
    (6, 3, HL), (12, 5, HL), (119, 4, HL), (111, 6, HL), (30, 3, HL),
    (8, 24, EDGE), (118, 25, EDGE), (22, 26, BOT), (104, 26, BOT), (60, 3, HL),
]


def gradient_color(i):
    """Цвет строки интерьера по её индексу сверху (ступенчатый градиент)."""
    if i == 0:
        return HL
    if i <= 5:
        return TOP
    if i <= 15:
        return MAIN
    if i <= 21:
        return BOT
    return EDGE


def build(text, font):
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.fontmode = "1"  # без сглаживания

    m = 1          # прозрачный отступ по краям
    border = 2     # толщина обводки

    # Вся кнопка - цвет обводки, затем интерьер поверх.
    d.rectangle([m, m, W - m - 1, H - m - 1], fill=BORDER)

    x0, y0 = m + border, m + border
    x1, y1 = W - m - border - 1, H - m - border - 1
    rows = y1 - y0 + 1
    for r in range(rows):
        d.line([(x0, y0 + r), (x1, y0 + r)], fill=gradient_color(r))

    # Боковой объём: левая кромка чуть светлее, правая чуть темнее.
    for r in range(1, rows - 1):
        c = gradient_color(r)
        if r <= 5:
            d.point((x0, y0 + r), fill=HL if r <= 2 else TOP)
        if r >= rows - 6:
            d.point((x1, y0 + r), fill=EDGE)

    # Декоративные пиксели.
    for (dx, dy, c) in DECO:
        if x0 <= dx <= x1 and y0 <= dy <= y1:
            d.point((dx, dy), fill=c)

    # Текст по центру, белый с тёмной тенью.
    bbox = d.textbbox((0, 0), text, font=font)
    tw = bbox[2] - bbox[0]
    th = bbox[3] - bbox[1]
    tx = (W - tw) // 2 - bbox[0]
    ty = (H - th) // 2 - bbox[1] - 1
    d.text((tx + 1, ty + 1), text, font=font, fill=BORDER)
    d.text((tx, ty), text, font=font, fill=WHITE)

    return img.resize((W * SCALE, H * SCALE), Image.NEAREST)


def main():
    os.makedirs(OUT, exist_ok=True)
    font = ImageFont.truetype(FONT_PATH, 16)
    for fname, text in BUTTONS:
        img = build(text, font)
        path = os.path.join(OUT, fname)
        img.save(path)
        print("written %s (%dx%d) - %s" % (path, img.width, img.height, text))


if __name__ == "__main__":
    main()
