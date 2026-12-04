# Стартовая деревушка (Акт I, Глава I)

Рыбацкий хутор, который генерируется у спавна на любом новом мире —
точка начала сюжета.

## Файлы

- `build_village.py` — генератор геометрии. Пишет структуру
  `EuphoriaBuilds/.../data/euphoria/structure/starter_village.nbt`
  (формат Structure Block, как из игрового структур-блока, но собрано кодом).
  Запуск: `python3 tools/village/build_village.py`. Зависимостей нет.

Подключение (worldgen, в ресурсах мода EuphoriaBuilds, namespace `euphoria`):

- `worldgen/structure/starter_village.json` — структура типа jigsaw,
  ставится на поверхность (`WORLD_SURFACE_WG`), вписывается в рельеф
  (`beard_thin`).
- `worldgen/template_pool/starter_village.json` — пул из одного элемента
  (сама .nbt), проекция `rigid`.
- `worldgen/structure_set/starter_village.json` — размещение
  `concentric_rings` рядом со спавном (одна деревня, ближнее кольцо).
- `tags/worldgen/biome/has_starter_village.json` — биомы, где появляется
  (равнины, луга, леса, тайга, саванна, пляжи и т.п.).

## Как править

Поменять постройки — в `build_village.py` (функции `cottage`, `well`,
`campfire`, `build`), затем перезапустить скрипт. Поменять, где и как
часто появляется — в `structure_set` и в биом-теге.

## Что ещё можно добавить

- Перенос точки спавна игрока прямо в деревню (Java-хук в моде).
- NPC первого акта, расставленные внутри деревни.
- Свои структуры следующих актов (деревни NPC Главы II, город Алексии).
