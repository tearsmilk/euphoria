#!/usr/bin/env python3
"""Генератор стартовой деревушки Euphoria (Акт I, Глава I).

Строит компактный рыбацкий хутор прямо кодом и сохраняет его как
структуру Minecraft (.nbt, формат Structure Block) в ресурсы EuphoriaRealm.
Структура подключается worldgen-датапаком и генерируется у спавна на
любом новом мире.

Запуск:
  python3 tools/village/build_village.py

Зависимостей нет (NBT пишется вручную, gzip из стандартной библиотеки).
"""
import gzip
import os
import struct

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
OUT = os.path.join(ROOT, "EuphoriaBuilds", "src", "main", "resources",
                   "data", "euphoria", "structure", "starter_village.nbt")

# DataVersion 1.21 (датафиксеры доведут до текущей версии при загрузке).
DATA_VERSION = 3953

# ----------------------------------------------------------------- NBT writer

TAG_END, TAG_BYTE, TAG_SHORT, TAG_INT, TAG_LONG = 0, 1, 2, 3, 4
TAG_FLOAT, TAG_DOUBLE, TAG_BYTE_ARRAY, TAG_STRING = 5, 6, 7, 8
TAG_LIST, TAG_COMPOUND, TAG_INT_ARRAY, TAG_LONG_ARRAY = 9, 10, 11, 12


def _str(s):
    b = s.encode("utf-8")
    return struct.pack(">H", len(b)) + b


def _payload(tag, value):
    if tag == TAG_INT:
        return struct.pack(">i", value)
    if tag == TAG_STRING:
        return _str(value)
    if tag == TAG_LIST:
        item_tag, items = value
        out = struct.pack(">b", item_tag) + struct.pack(">i", len(items))
        for it in items:
            out += _payload(item_tag, it)
        return out
    if tag == TAG_COMPOUND:
        out = b""
        for name, (t, v) in value.items():
            out += struct.pack(">b", t) + _str(name) + _payload(t, v)
        out += struct.pack(">b", TAG_END)
        return out
    raise ValueError("unsupported tag %d" % tag)


def write_nbt(path, root_compound):
    data = struct.pack(">b", TAG_COMPOUND) + _str("") + _payload(TAG_COMPOUND, root_compound)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with gzip.open(path, "wb") as f:
        f.write(data)


# ----------------------------------------------------------------- blocks

blocks = {}          # (x,y,z) -> state string "name" или "name|k=v,k=v"
palette_order = []   # порядок уникальных состояний
palette_index = {}


def state_key(name, props):
    if not props:
        return name
    return name + "|" + ",".join("%s=%s" % (k, props[k]) for k in sorted(props))


def put(x, y, z, name, **props):
    key = state_key(name, props)
    if key not in palette_index:
        palette_index[key] = len(palette_order)
        palette_order.append((name, dict(props)))
    blocks[(x, y, z)] = key


def fill(x1, y1, z1, x2, y2, z2, name, **props):
    for x in range(min(x1, x2), max(x1, x2) + 1):
        for y in range(min(y1, y2), max(y1, y2) + 1):
            for z in range(min(z1, z2), max(z1, z2) + 1):
                put(x, y, z, name, **props)


# ----------------------------------------------------------------- постройки

def cottage(ox, oz, door_facing):
    """Домик 5x5 с полом, стенами, окном, дверью, крышей и интерьером.
    Угол (ox,oz) - минимальные x,z. Пол на y=1."""
    x2, z2 = ox + 4, oz + 4
    # фундамент под полом
    fill(ox, 0, oz, x2, 0, z2, "minecraft:cobblestone")
    # пол
    fill(ox, 1, oz, x2, 1, z2, "minecraft:oak_planks")
    # стены y=2..4
    for y in range(2, 5):
        for x in range(ox, x2 + 1):
            put(x, y, oz, "minecraft:oak_planks")
            put(x, y, z2, "minecraft:oak_planks")
        for z in range(oz, z2 + 1):
            put(ox, y, z, "minecraft:oak_planks")
            put(x2, y, z, "minecraft:oak_planks")
    # угловые брёвна
    for (cx, cz) in ((ox, oz), (ox, z2), (x2, oz), (x2, z2)):
        for y in range(2, 5):
            put(cx, y, cz, "minecraft:oak_log", axis="y")
    # окна (стеклянные панели) по бокам
    put(ox, 3, oz + 2, "minecraft:glass_pane")
    put(x2, 3, oz + 2, "minecraft:glass_pane")
    put(ox + 2, 3, z2, "minecraft:glass_pane")
    # дверной проём на передней стене (к door_facing)
    if door_facing == "south":
        dx, dz = ox + 2, z2
    elif door_facing == "north":
        dx, dz = ox + 2, oz
    elif door_facing == "east":
        dx, dz = x2, oz + 2
    else:  # west
        dx, dz = ox, oz + 2
    put(dx, 2, dz, "minecraft:oak_door", facing=door_facing, half="lower", hinge="left", open="false", powered="false")
    put(dx, 3, dz, "minecraft:oak_door", facing=door_facing, half="upper", hinge="left", open="false", powered="false")
    # крыша из ступеней (двускатная по оси X)
    midx = ox + 2
    for i in range(0, 3):
        y = 5 + i
        left = ox + i
        right = x2 - i
        for z in range(oz, z2 + 1):
            if left <= midx:
                put(left, y, z, "minecraft:oak_stairs", facing="east", half="bottom")
            if right >= midx and right != left:
                put(right, y, z, "minecraft:oak_stairs", facing="west", half="bottom")
        # конёк
        if left == right:
            for z in range(oz, z2 + 1):
                put(left, y, z, "minecraft:oak_planks")
    # интерьер
    put(ox + 1, 2, oz + 1, "minecraft:crafting_table")
    put(ox + 3, 2, oz + 1, "minecraft:chest", facing=door_facing)
    put(ox + 1, 2, z2 - 1, "minecraft:red_bed", facing="south", part="foot", occupied="false")
    put(ox + 1, 2, z2, "minecraft:red_bed", facing="south", part="head", occupied="false")
    # свет внутри
    put(ox + 2, 4, oz + 2, "minecraft:lantern", hanging="true")


def well(cx, cz):
    """Колодец 3x3 в центре на (cx,cz)."""
    for x in range(cx - 1, cx + 2):
        for z in range(cz - 1, cz + 2):
            put(x, 1, z, "minecraft:cobblestone")
    put(cx, 1, cz, "minecraft:water", level="0")
    for (x, z) in ((cx - 1, cz - 1), (cx - 1, cz + 1), (cx + 1, cz - 1), (cx + 1, cz + 1)):
        for y in range(2, 4):
            put(x, y, z, "minecraft:cobblestone_wall")
    # крыша колодца
    for x in range(cx - 1, cx + 2):
        for z in range(cz - 1, cz + 2):
            put(x, 4, z, "minecraft:oak_slab", type="bottom")
    put(cx, 3, cz, "minecraft:lantern", hanging="true")


def campfire(cx, cz):
    put(cx, 1, cz, "minecraft:campfire", lit="true", facing="north", signal_fire="false")
    # брёвна-скамьи вокруг
    put(cx - 2, 1, cz, "minecraft:oak_log", axis="z")
    put(cx + 2, 1, cz, "minecraft:oak_log", axis="z")
    put(cx, 1, cz - 2, "minecraft:oak_log", axis="x")
    put(cx, 1, cz + 2, "minecraft:oak_log", axis="x")


def lamp_post(x, z):
    put(x, 1, z, "minecraft:oak_fence")
    put(x, 2, z, "minecraft:oak_fence")
    put(x, 3, z, "minecraft:lantern", hanging="true")


def notice_board(x, z):
    """Квестовая доска у колодца: кафедра на помосте."""
    put(x, 1, z, "minecraft:oak_planks")
    put(x, 2, z, "minecraft:lectern", facing="south", has_book="false", powered="false")


# ----------------------------------------------------------------- компоновка

def build():
    size = 25  # 0..24 по x и z
    # земля-основание: y=0 слой земли, y=1 - тропинки/трава
    fill(0, 0, 0, size - 1, 0, size - 1, "minecraft:dirt")
    for x in range(size):
        for z in range(size):
            # травяная кайма, внутри - земляная тропа
            edge = x == 0 or z == 0 or x == size - 1 or z == size - 1
            put(x, 1, z, "minecraft:grass_block" if edge else "minecraft:dirt_path")

    center = size // 2  # 12
    well(center, center)
    notice_board(center + 2, center)
    campfire(center, 4)

    # три домика по углам, дверями к центру
    cottage(2, 2, "south")
    cottage(size - 7, 2, "south")
    cottage(2, size - 7, "north")

    # фонари вдоль тропы
    for (x, z) in ((6, center), (size - 7, center), (center, size - 6)):
        lamp_post(x, z)

    # немного цветов и травы для вида
    for (x, z) in ((5, 5), (size - 6, 5), (5, size - 6), (size - 6, size - 6), (center - 3, center + 3)):
        put(x, 2, z, "minecraft:poppy")
    for (x, z) in ((7, 7), (size - 8, 7), (center + 4, center - 4)):
        put(x, 2, z, "minecraft:short_grass")


# ----------------------------------------------------------------- сериализация

def main():
    build()
    xs = [p[0] for p in blocks]
    ys = [p[1] for p in blocks]
    zs = [p[2] for p in blocks]
    sx, sy, sz = max(xs) + 1, max(ys) + 1, max(zs) + 1

    palette = []
    for name, props in palette_order:
        entry = {"Name": (TAG_STRING, name)}
        if props:
            entry["Properties"] = (TAG_COMPOUND,
                                   {k: (TAG_STRING, str(v)) for k, v in props.items()})
        palette.append((TAG_COMPOUND, entry))

    block_list = []
    for (x, y, z), key in sorted(blocks.items()):
        block_list.append((TAG_COMPOUND, {
            "state": (TAG_INT, palette_index[key]),
            "pos": (TAG_LIST, (TAG_INT, [x, y, z])),
        }))

    root = {
        "DataVersion": (TAG_INT, DATA_VERSION),
        "size": (TAG_LIST, (TAG_INT, [sx, sy, sz])),
        "palette": (TAG_LIST, (TAG_COMPOUND, [p[1] for p in palette])),
        "blocks": (TAG_LIST, (TAG_COMPOUND, [b[1] for b in block_list])),
        "entities": (TAG_LIST, (TAG_COMPOUND, [])),
    }
    write_nbt(OUT, root)
    print("written %s" % OUT)
    print("size = %dx%dx%d, blocks = %d, palette = %d" %
          (sx, sy, sz, len(block_list), len(palette)))


if __name__ == "__main__":
    main()
