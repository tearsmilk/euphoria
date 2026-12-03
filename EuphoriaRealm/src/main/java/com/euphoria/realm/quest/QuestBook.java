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
        public List<Quest> quests = new ArrayList<>();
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
