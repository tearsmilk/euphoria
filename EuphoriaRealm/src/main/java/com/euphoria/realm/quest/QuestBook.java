package com.euphoria.realm.quest;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * Описание всех квестов: главы (вкладки книги), квесты на холсте, задачи и награды.
 *
 * <p>Загружается из JSON (см. {@link QuestLoader}) и целиком передаётся клиенту,
 * поэтому классы - простые контейнеры полей, которые читает Gson.
 */
public final class QuestBook {

    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public List<Chapter> chapters = new ArrayList<>();

    public Quest findQuest(String id) {
        for (Chapter chapter : this.chapters) {
            for (Quest quest : chapter.quests) {
                if (quest.id.equals(id)) {
                    return quest;
                }
            }
        }
        return null;
    }

    /** Глава - одна вкладка слева в книге. */
    public static final class Chapter {
        public String id = "";
        /** Заголовок группы, в которую глава попадает в списке слева. */
        public String group = "";
        public String title = "";
        public String icon = "minecraft:book";
        public int order = 0;
        /** Отметка удалённой главы в папке квестов (см. QuestLoader). */
        public boolean removed = false;
        /** Фон холста главы (водяной знак из айтема или текстуры). */
        public Background background;
        /** Оформленные зоны-«пачки» вокруг групп квестов. */
        public List<Region> regions = new ArrayList<>();
        public List<Quest> quests = new ArrayList<>();
    }

    /**
     * Фон холста: либо повтор ванильного айтема водяным знаком
     * ({@code type="item"}, {@code item}), либо кастомная текстура
     * ({@code type="texture"}, {@code texture} - путь вида
     * {@code euphoria:textures/gui/quests/alcohol.png}).
     */
    public static final class Background {
        public String type = "item";
        public String item;
        public String texture;
        /** Прозрачность водяного знака 0..1. */
        public float alpha = 0.10F;
        /** Шаг тайла в клетках сетки (для type=item). */
        public double tile = 3.0;
    }

    /**
     * Оформленная зона на холсте (в клетках сетки): полупрозрачная подложка,
     * рамка из айтема по периметру (например, пшеница вокруг «пивной» ветки),
     * необязательный водяной знак внутри и подпись.
     */
    public static final class Region {
        public String title = "";
        public double x = 0;
        public double y = 0;
        public double w = 4;
        public double h = 4;
        /** Цвет заливки ARGB, например "#22402080". Пусто - без заливки. */
        public String fill = "";
        /** Айтем-рамка по периметру зоны. */
        public String borderItem = "";
        /** Айтем-водяной знак внутри зоны. */
        public String bgItem = "";
        /** Кастомная текстура внутри зоны. */
        public String bgTexture = "";
        public float alpha = 0.12F;
    }

    /** Квест - узел на холсте главы. */
    public static final class Quest {
        public String id = "";
        public String title = "";
        public String subtitle = "";
        public List<String> description = new ArrayList<>();
        public String icon = "minecraft:paper";
        /** Позиция на холсте в клетках сетки. */
        public double x = 0;
        public double y = 0;
        /** square, circle, diamond. */
        public String shape = "square";
        public double size = 1.0;
        public List<String> dependencies = new ArrayList<>();
        public List<Task> tasks = new ArrayList<>();
        public List<Reward> rewards = new ArrayList<>();
    }

    /**
     * Задача квеста.
     * <ul>
     *   <li>{@code checkmark} - отметить вручную;</li>
     *   <li>{@code item} - иметь в инвентаре {@code count} предметов {@code item}
     *       ({@code consume=true} - сдать кнопкой, предметы забираются);</li>
     *   <li>{@code kill} - убить {@code count} существ {@code entity};</li>
     *   <li>{@code location} - прийти в радиус {@code radius} от точки
     *       {@code x,y,z} в измерении {@code dimension}.</li>
     * </ul>
     */
    public static final class Task {
        public String type = "checkmark";
        public String title = "";
        public String item;
        public String entity;
        public String dimension = "minecraft:overworld";
        public int count = 1;
        public boolean consume = false;
        public double x;
        public double y;
        public double z;
        public double radius = 5;
        public String icon;

        /** Сколько единиц прогресса нужно для выполнения. */
        public int target() {
            return switch (this.type) {
                case "item", "kill" -> Math.max(1, this.count);
                default -> 1;
            };
        }
    }

    /** Награда: {@code item} (item + count) или {@code xp} (amount). */
    public static final class Reward {
        public String type = "item";
        public String item;
        public int count = 1;
        public int amount = 0;
    }
}
