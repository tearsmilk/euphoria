# EuphoriaClient

Клиентский мод сборки Euphoria для Minecraft 1.21.11 (Fabric). Заменяет ванильные
экраны на собственные: главное меню, меню паузы (Esc) и инвентарь. Дальше список
экранов можно расширять.

## Версии

- Minecraft: 1.21.11
- Fabric Loader: 0.20.1
- Yarn mappings: 1.21.11+build.6
- Fabric API: 0.140.0+1.21.11
- Fabric Loom: 1.14
- Java: 21

## Как это работает

Подмена экранов сделана через миксин `MinecraftClientMixin`, который
перехватывает `MinecraftClient.setScreen(...)` и подставляет наш экран, если
для ванильного есть замена (`ScreenReplacer`). Наши экраны помечены интерфейсом
`EuphoriaScreenMarker`, чтобы не подменяться повторно.

Заменяемые экраны:

- `TitleScreen` -> `EuphoriaTitleScreen` (главное меню, полностью наше)
- `GameMenuScreen` -> `EuphoriaPauseScreen` (меню паузы, полностью наше)
- `InventoryScreen` -> `EuphoriaInventoryScreen` (пока наследует ванильный,
  заменён только фон; полную текстуру окна добавим после утверждения стиля)

## Стиль

Сейчас используются нейтральные плейсхолдеры: градиентный фон и системный шрифт,
цвета заданы в `com.euphoria.client.theme.Theme`. Реальные ассеты (фон, логотип,
текстуры кнопок и окна инвентаря) добавим после выбора стиля.

## Сборка

```bash
./gradlew build
```

Готовый jar появится в `build/libs/euphoriaclient-0.1.0.jar`. Для запуска в среде
разработки: `./gradlew runClient`.

## Структура

```
src/main/java/com/euphoria/client/
  EuphoriaClient.java              точка входа (ClientModInitializer)
  theme/Theme.java                 палитра-плейсхолдер
  screen/
    EuphoriaScreenMarker.java      маркер наших экранов
    ScreenReplacer.java            какой экран на что меняем
    EuphoriaTitleScreen.java       главное меню
    EuphoriaPauseScreen.java       меню паузы
    EuphoriaInventoryScreen.java   инвентарь
  mixin/client/
    MinecraftClientMixin.java      перехват setScreen
src/main/resources/
  fabric.mod.json
  euphoriaclient.client.mixins.json
  assets/euphoriaclient/lang/      en_us, ru_ru
```
