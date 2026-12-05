package com.euphoria.realm.quest;

import com.euphoria.realm.EuphoriaRealm;
import com.euphoria.realm.item.ZlotieItems;
import com.euphoria.realm.net.QuestPayloads;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.WorldSavePath;

import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Серверная часть квестов: описание книги, прогресс игроков, проверка задач,
 * выдача наград и синхронизация с клиентом.
 *
 * <p>Прогресс хранится в {@code <мир>/euphoriarealm/quest_progress.json}.
 */
public final class QuestManager {

    private static final Type PROGRESS_TYPE = new TypeToken<Map<UUID, PlayerProgress>>() { }.getType();

    private static QuestBook book = new QuestBook();
    private static String bookJson = "{}";
    private static Map<UUID, PlayerProgress> progress = new HashMap<>();
    private static Path progressFile;
    private static boolean dirty;

    private QuestManager() {
    }

    // ------------------------------------------------------------------ жизненный цикл

    public static void onServerStarted(MinecraftServer server) {
        reloadBook();
        progressFile = server.getSavePath(WorldSavePath.ROOT).resolve("euphoriarealm").resolve("quest_progress.json");
        progress = new HashMap<>();
        if (Files.exists(progressFile)) {
            try (Reader reader = Files.newBufferedReader(progressFile, StandardCharsets.UTF_8)) {
                Map<UUID, PlayerProgress> loaded = QuestBook.GSON.fromJson(reader, PROGRESS_TYPE);
                if (loaded != null) {
                    progress.putAll(loaded);
                }
            } catch (Exception e) {
                EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Не удалось прочитать прогресс квестов", e);
            }
        }
    }

    public static void onServerStopping(MinecraftServer server) {
        save();
    }

    public static void reloadBook() {
        book = QuestLoader.load();
        bookJson = QuestBook.GSON.toJson(book);
    }

    // ------------------------------------------------------------------ редактор

    /** Правка книги из внутриигрового редактора. */
    public static void onEdit(ServerPlayerEntity player, String op, String data) {
        MinecraftServer server = player.getCommandSource().getServer();
        try {
            switch (op) {
                case "save_chapter" -> {
                    QuestBook.Chapter chapter = QuestLoader.sanitize(QuestBook.GSON.fromJson(data, QuestBook.Chapter.class));
                    String error = validate(chapter);
                    if (error != null) {
                        player.sendMessage(Text.literal("Редактор: " + error).formatted(Formatting.RED), false);
                        syncBook(player);
                        return;
                    }
                    chapter.removed = false;
                    QuestLoader.saveChapter(chapter);
                    book.chapters.removeIf(c -> c.id.equals(chapter.id));
                    book.chapters.add(chapter);
                    book.chapters.sort(java.util.Comparator.comparingInt(c -> c.order));
                }
                case "delete_chapter" -> {
                    if (book.chapters.removeIf(c -> c.id.equals(data))) {
                        QuestLoader.removeChapter(data);
                    }
                }
                default -> {
                    return;
                }
            }
        } catch (Exception e) {
            EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Ошибка редактора ({})", op, e);
            player.sendMessage(Text.literal("Редактор: не удалось сохранить, подробности в логе сервера")
                    .formatted(Formatting.RED), false);
            syncBook(player);
            return;
        }
        bookJson = QuestBook.GSON.toJson(book);
        for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList()) {
            syncBook(other);
            PlayerProgress p = get(other);
            updatePassive(other, p);
            syncProgress(other);
        }
    }

    private static String validate(QuestBook.Chapter chapter) {
        if (chapter == null || chapter.id == null || !chapter.id.matches("[a-z0-9_./-]{1,64}")) {
            return "id главы - латиница в нижнем регистре, цифры и _ . / -";
        }
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (QuestBook.Quest quest : chapter.quests) {
            if (quest.id == null || quest.id.isBlank()) {
                return "у квеста пустой id";
            }
            if (!ids.add(quest.id)) {
                return "повтор id квеста " + quest.id;
            }
            for (QuestBook.Chapter other : book.chapters) {
                if (other.id.equals(chapter.id)) {
                    continue;
                }
                for (QuestBook.Quest q : other.quests) {
                    if (q.id.equals(quest.id)) {
                        return "id " + quest.id + " уже занят в главе " + other.title;
                    }
                }
            }
        }
        return null;
    }

    public static void save() {
        if (progressFile == null) {
            return;
        }
        try {
            Files.createDirectories(progressFile.getParent());
            Path tmp = progressFile.resolveSibling("quest_progress.json.tmp");
            try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                QuestBook.GSON.toJson(progress, PROGRESS_TYPE, writer);
            }
            Files.move(tmp, progressFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            dirty = false;
        } catch (Exception e) {
            EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Не удалось сохранить прогресс квестов", e);
        }
    }

    public static String progressFile() {
        return progressFile == null ? "(мир не загружен)" : progressFile.toAbsolutePath().toString();
    }

    public static PlayerProgress get(ServerPlayerEntity player) {
        return progress.computeIfAbsent(player.getUuid(), id -> new PlayerProgress());
    }

    public static void reset(ServerPlayerEntity player) {
        progress.put(player.getUuid(), new PlayerProgress());
        dirty = true;
        syncProgress(player);
    }

    // ------------------------------------------------------------------ синхронизация

    public static void onJoin(ServerPlayerEntity player) {
        syncBook(player);
        updatePassive(player, get(player));
        syncProgress(player);
    }

    public static void syncBook(ServerPlayerEntity player) {
        ServerPlayNetworking.send(player, new QuestPayloads.BookPayload(bookJson));
    }

    public static void syncProgress(ServerPlayerEntity player) {
        ServerPlayNetworking.send(player, new QuestPayloads.ProgressPayload(QuestBook.GSON.toJson(get(player))));
    }

    // ------------------------------------------------------------------ проверки задач

    /** Раз в секунду: предметы в инвентаре и посещение мест. */
    public static void onServerTick(MinecraftServer server) {
        int ticks = server.getTicks();
        if (ticks % 20 == 0) {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
                PlayerProgress p = get(player);
                if (updatePassive(player, p)) {
                    syncProgress(player);
                }
            }
        }
        if (dirty && ticks % 600 == 0) {
            save();
        }
    }

    /**
     * Проверка задач, которые выполняются сами: предметы без сдачи и места.
     * Возвращает true, если что-то изменилось.
     */
    private static boolean updatePassive(ServerPlayerEntity player, PlayerProgress p) {
        if (player.isSpectator()) {
            return false;
        }
        boolean changed = false;
        for (QuestBook.Chapter chapter : book.chapters) {
            for (QuestBook.Quest quest : chapter.quests) {
                if (p.isCompleted(quest) || !p.isUnlocked(quest)) {
                    continue;
                }
                for (int i = 0; i < quest.tasks.size(); i++) {
                    QuestBook.Task task = quest.tasks.get(i);
                    if (p.isTaskDone(quest, i)) {
                        continue;
                    }
                    int value = -1;
                    if ("item".equals(task.type) && !task.consume) {
                        value = Math.min(task.target(), countItem(player, task.item));
                    } else if ("location".equals(task.type) && isAt(player, task)) {
                        value = 1;
                    }
                    if (value > p.get(quest.id, i)) {
                        p.tasks.put(PlayerProgress.key(quest.id, i), value);
                        changed = true;
                    }
                }
            }
        }
        if (changed) {
            dirty = true;
            checkCompletion(player, p);
        }
        return changed;
    }

    public static void onKill(ServerPlayerEntity player, LivingEntity killed) {
        String type = Registries.ENTITY_TYPE.getId(killed.getType()).toString();
        PlayerProgress p = get(player);
        boolean changed = false;
        for (QuestBook.Chapter chapter : book.chapters) {
            for (QuestBook.Quest quest : chapter.quests) {
                if (p.isCompleted(quest) || !p.isUnlocked(quest)) {
                    continue;
                }
                for (int i = 0; i < quest.tasks.size(); i++) {
                    QuestBook.Task task = quest.tasks.get(i);
                    if ("kill".equals(task.type) && type.equals(task.entity) && !p.isTaskDone(quest, i)) {
                        p.tasks.put(PlayerProgress.key(quest.id, i), p.get(quest.id, i) + 1);
                        changed = true;
                    }
                }
            }
        }
        if (changed) {
            dirty = true;
            checkCompletion(player, p);
            syncProgress(player);
        }
    }

    /** Действие из книги: отметка, сдача предметов, получение награды. */
    public static void onAction(ServerPlayerEntity player, String action, String questId, int taskIndex) {
        QuestBook.Quest quest = book.findQuest(questId);
        if (quest == null) {
            return;
        }
        PlayerProgress p = get(player);
        switch (action) {
            case "check" -> {
                if (validTask(quest, taskIndex) && p.isUnlocked(quest) && !p.isCompleted(quest)
                        && "checkmark".equals(quest.tasks.get(taskIndex).type)) {
                    p.tasks.put(PlayerProgress.key(quest.id, taskIndex), 1);
                    dirty = true;
                    checkCompletion(player, p);
                }
            }
            case "submit" -> {
                if (validTask(quest, taskIndex) && p.isUnlocked(quest) && !p.isCompleted(quest)) {
                    QuestBook.Task task = quest.tasks.get(taskIndex);
                    if ("item".equals(task.type) && task.consume && !p.isTaskDone(quest, taskIndex)) {
                        int have = p.get(quest.id, taskIndex);
                        int taken = takeItem(player, task.item, task.target() - have);
                        if (taken > 0) {
                            p.tasks.put(PlayerProgress.key(quest.id, taskIndex), have + taken);
                            dirty = true;
                            checkCompletion(player, p);
                        }
                    }
                }
            }
            case "claim" -> {
                if (p.canClaim(quest)) {
                    p.claimed.add(quest.id);
                    dirty = true;
                    giveRewards(player, quest);
                }
            }
            default -> {
                return;
            }
        }
        syncProgress(player);
    }

    private static boolean validTask(QuestBook.Quest quest, int index) {
        return index >= 0 && index < quest.tasks.size();
    }

    /**
     * Завершает квесты, у которых выполнены все задачи. Повторяет проход,
     * пока что-то меняется: открытый квест без задач завершится сразу.
     */
    private static void checkCompletion(ServerPlayerEntity player, PlayerProgress p) {
        boolean again = true;
        while (again) {
            again = false;
            for (QuestBook.Chapter chapter : book.chapters) {
                for (QuestBook.Quest quest : chapter.quests) {
                    if (!p.isCompleted(quest) && p.isUnlocked(quest) && !quest.tasks.isEmpty() && p.allTasksDone(quest)) {
                        p.completed.add(quest.id);
                        dirty = true;
                        again = true;
                        player.sendMessage(Text.literal("Квест выполнен: ").formatted(Formatting.GREEN)
                                .append(Text.literal(quest.title).formatted(Formatting.WHITE)), false);
                        if (!quest.rewards.isEmpty()) {
                            player.sendMessage(Text.literal("Награда ждёт в книге квестов (G).")
                                    .formatted(Formatting.GRAY), false);
                        }
                    }
                }
            }
        }
    }

    private static void giveRewards(ServerPlayerEntity player, QuestBook.Quest quest) {
        for (QuestBook.Reward reward : quest.rewards) {
            String type = reward.type == null ? "" : reward.type;
            switch (type) {
                case "xp" -> player.addExperience(Math.max(0, reward.amount));
                case "zlotie" -> giveZlotie(player, Math.max(0, reward.amount));
                case "item" -> {
                    Item item = item(reward.item);
                    if (item != Items.AIR && reward.count > 0) {
                        player.getInventory().offerOrDrop(new ItemStack(item, reward.count));
                    }
                }
                default -> {
                }
            }
        }
    }

    /** Выдаёт игроку злоты (валюта за квесты), раскладывая по стопкам до 64. */
    private static void giveZlotie(ServerPlayerEntity player, int amount) {
        if (amount <= 0) {
            return;
        }
        int left = amount;
        while (left > 0) {
            int stack = Math.min(64, left);
            player.getInventory().offerOrDrop(new ItemStack(ZlotieItems.ZLOTIE, stack));
            left -= stack;
        }
        player.sendMessage(Text.literal("+" + amount + " злотых").formatted(Formatting.GOLD), false);
    }

    // ------------------------------------------------------------------ утилиты

    public static Item item(String id) {
        Identifier identifier = id == null ? null : Identifier.tryParse(id);
        if (identifier == null) {
            return Items.AIR;
        }
        return Registries.ITEM.get(identifier);
    }

    private static int countItem(ServerPlayerEntity player, String id) {
        Item item = item(id);
        if (item == Items.AIR) {
            return 0;
        }
        int count = 0;
        for (ItemStack stack : player.getInventory().getMainStacks()) {
            if (stack.isOf(item)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    private static int takeItem(ServerPlayerEntity player, String id, int max) {
        Item item = item(id);
        if (item == Items.AIR || max <= 0) {
            return 0;
        }
        int taken = 0;
        for (ItemStack stack : player.getInventory().getMainStacks()) {
            if (taken >= max) {
                break;
            }
            if (stack.isOf(item)) {
                int n = Math.min(stack.getCount(), max - taken);
                stack.decrement(n);
                taken += n;
            }
        }
        if (taken > 0) {
            player.getInventory().markDirty();
        }
        return taken;
    }

    private static boolean isAt(ServerPlayerEntity player, QuestBook.Task task) {
        String dim = player.getEntityWorld().getRegistryKey().getValue().toString();
        if (!dim.equals(task.dimension)) {
            return false;
        }
        double dx = player.getX() - task.x;
        double dy = player.getY() - task.y;
        double dz = player.getZ() - task.z;
        return dx * dx + dy * dy + dz * dz <= task.radius * task.radius;
    }
}
