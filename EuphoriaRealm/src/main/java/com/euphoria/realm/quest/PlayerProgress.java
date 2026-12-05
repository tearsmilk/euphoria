package com.euphoria.realm.quest;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Прогресс одного игрока. Хранится на сервере и копией уходит клиенту.
 */
public final class PlayerProgress {

    /**
     * Режим тестирования: все квесты открыты сразу, зависимости не проверяются.
     * Флаг общий для сервера и клиента, поэтому книга и сервер видят одно и то же.
     * Перед релизом поставить false.
     */
    public static final boolean ALL_QUESTS_UNLOCKED = false;

    /** Прогресс задач: ключ "questId#номер задачи". */
    public Map<String, Integer> tasks = new HashMap<>();
    public Set<String> completed = new LinkedHashSet<>();
    public Set<String> claimed = new LinkedHashSet<>();

    public static String key(String questId, int task) {
        return questId + "#" + task;
    }

    public int get(String questId, int task) {
        return this.tasks.getOrDefault(key(questId, task), 0);
    }

    public boolean isTaskDone(QuestBook.Quest quest, int task) {
        return get(quest.id, task) >= quest.tasks.get(task).target();
    }

    public boolean allTasksDone(QuestBook.Quest quest) {
        for (int i = 0; i < quest.tasks.size(); i++) {
            if (!isTaskDone(quest, i)) {
                return false;
            }
        }
        return true;
    }

    public boolean isCompleted(QuestBook.Quest quest) {
        return this.completed.contains(quest.id);
    }

    /** Квест открыт, если выполнены все его зависимости. */
    public boolean isUnlocked(QuestBook.Quest quest) {
        if (ALL_QUESTS_UNLOCKED) {
            return true;
        }
        for (String dep : quest.dependencies) {
            if (!this.completed.contains(dep)) {
                return false;
            }
        }
        return true;
    }

    public boolean canClaim(QuestBook.Quest quest) {
        return isCompleted(quest) && !quest.rewards.isEmpty() && !this.claimed.contains(quest.id);
    }
}
