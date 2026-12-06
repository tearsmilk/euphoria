package com.euphoria.realm.quest;

import com.euphoria.realm.EuphoriaRealm;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Загрузка и сохранение квестов.
 *
 * <p>Папка квестов: {@code config/euphoriarealm/quests/}, одна глава - один JSON-файл.
 * При первом запуске туда выгружаются встроенные главы мода, дальше книга
 * читается из этой папки, и туда же пишет внутриигровой редактор.
 * Перед каждой перезаписью старый файл копируется в
 * {@code config/euphoriarealm/quests_backup/}.
 *
 * <p>Встроенные главы ({@code data/euphoriarealm/quests/index.json} в моде)
 * подгружаются только если главы с таким id нет в папке.
 */
public final class QuestLoader {

    private static final String BUILTIN_DIR = "/data/euphoriarealm/quests/";

    /** Файл, из которого пришла каждая глава папки (id главы -> путь). */
    private static final Map<String, Path> FILES = new HashMap<>();

    private QuestLoader() {
    }

    public static Path questsDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("euphoriarealm").resolve("quests");
    }

    public static Path backupDir() {
        return FabricLoader.getInstance().getConfigDir().resolve("euphoriarealm").resolve("quests_backup");
    }

    public static QuestBook load() {
        Map<String, QuestBook.Chapter> builtin = new LinkedHashMap<>();
        for (String file : builtinFiles()) {
            try (InputStream in = QuestLoader.class.getResourceAsStream(BUILTIN_DIR + file)) {
                if (in == null) {
                    EuphoriaRealm.LOGGER.warn("[EuphoriaRealm] Нет встроенного файла квестов {}", file);
                    continue;
                }
                QuestBook.Chapter chapter = readChapter(new InputStreamReader(in, StandardCharsets.UTF_8));
                if (valid(chapter, file)) {
                    builtin.put(chapter.id, chapter);
                }
            } catch (Exception e) {
                EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Ошибка во встроенном файле квестов {}", file, e);
            }
        }

        Path dir = questsDir();
        exportIfEmpty(dir, builtin);

        Map<String, QuestBook.Chapter> chapters = new LinkedHashMap<>(builtin);
        FILES.clear();
        if (Files.isDirectory(dir)) {
            try (Stream<Path> files = Files.list(dir)) {
                files.filter(p -> p.getFileName().toString().endsWith(".json"))
                        .sorted()
                        .forEach(p -> {
                            try (Reader reader = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                                QuestBook.Chapter chapter = readChapter(reader);
                                if (valid(chapter, p.toString())) {
                                    chapters.put(chapter.id, chapter);
                                    FILES.put(chapter.id, p);
                                }
                            } catch (Exception e) {
                                EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Ошибка в файле квестов {}", p, e);
                            }
                        });
            } catch (IOException e) {
                EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Не удалось прочитать {}", dir, e);
            }
        }

        QuestBook book = new QuestBook();
        for (QuestBook.Chapter chapter : chapters.values()) {
            if (!chapter.removed) {
                book.chapters.add(chapter);
            }
        }
        book.chapters.sort(Comparator.comparingInt(c -> c.order));
        int quests = book.chapters.stream().mapToInt(c -> c.quests.size()).sum();
        EuphoriaRealm.LOGGER.info("[EuphoriaRealm] Загружено глав: {}, квестов: {} (папка {})",
                book.chapters.size(), quests, dir);
        return book;
    }

    /** Сохраняет главу в папку квестов (с резервной копией прежнего файла). */
    public static void saveChapter(QuestBook.Chapter chapter) throws IOException {
        Path dir = questsDir();
        Files.createDirectories(dir);
        Path file = FILES.computeIfAbsent(chapter.id, id -> dir.resolve(fileName(id)));
        backup(file);
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try (Writer writer = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
            QuestBook.GSON.toJson(chapter, writer);
        }
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    }

    /**
     * Удаляет главу: файл заменяется отметкой {@code "removed": true},
     * чтобы встроенная глава с тем же id не вернулась.
     */
    public static void removeChapter(String id) throws IOException {
        QuestBook.Chapter stub = new QuestBook.Chapter();
        stub.id = id;
        stub.title = "(удалена)";
        stub.removed = true;
        saveChapter(stub);
    }

    private static void backup(Path file) {
        if (!Files.exists(file)) {
            return;
        }
        try {
            Path dir = backupDir();
            Files.createDirectories(dir);
            String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
            String name = file.getFileName().toString().replace(".json", "") + "-" + stamp + ".json";
            Files.copy(file, dir.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            EuphoriaRealm.LOGGER.warn("[EuphoriaRealm] Не удалось сделать резервную копию {}", file, e);
        }
    }

    private static void exportIfEmpty(Path dir, Map<String, QuestBook.Chapter> builtin) {
        try {
            Files.createDirectories(dir);
            boolean empty;
            try (Stream<Path> files = Files.list(dir)) {
                empty = files.noneMatch(p -> p.getFileName().toString().endsWith(".json"));
            }
            writeReadme(dir);
            if (!empty) {
                return;
            }
            for (QuestBook.Chapter chapter : builtin.values()) {
                try (Writer writer = Files.newBufferedWriter(dir.resolve(fileName(chapter.id)), StandardCharsets.UTF_8)) {
                    QuestBook.GSON.toJson(chapter, writer);
                }
            }
            EuphoriaRealm.LOGGER.info("[EuphoriaRealm] Встроенные главы выгружены в {}", dir);
        } catch (IOException e) {
            EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Не удалось подготовить папку квестов {}", dir, e);
        }
    }

    private static void writeReadme(Path dir) throws IOException {
        Path readme = dir.resolve("README.txt");
        if (Files.exists(readme)) {
            return;
        }
        Files.writeString(readme, String.join("\n",
                "Папка квестов EuphoriaRealm.",
                "",
                "Одна глава книги - один JSON-файл. Править можно здесь или в игре:",
                "книга квестов (G) -> кнопка \"Редактор\".",
                "После ручной правки файлов: /equests reload.",
                "",
                "Резервные копии перед каждой перезаписью: ../quests_backup/",
                "Прогресс игроков хранится в мире: <мир>/euphoriarealm/quest_progress.json",
                "",
                "Типы задач: checkmark, item (item, count, consume), kill (entity, count),",
                "location (dimension, x, y, z, radius).",
                "Типы наград: item (item, count), xp (amount).",
                "Формы квестов: square, circle, diamond.",
                ""), StandardCharsets.UTF_8);
    }

    public static String fileName(String chapterId) {
        return chapterId.replaceAll("[^a-zA-Z0-9_.-]", "_") + ".json";
    }

    private static String[] builtinFiles() {
        try (InputStream in = QuestLoader.class.getResourceAsStream(BUILTIN_DIR + "index.json")) {
            if (in == null) {
                return new String[0];
            }
            JsonArray array = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("chapters");
            String[] result = new String[array.size()];
            int i = 0;
            for (JsonElement element : array) {
                result[i++] = element.getAsString();
            }
            return result;
        } catch (Exception e) {
            EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Ошибка в index.json квестов", e);
            return new String[0];
        }
    }

    public static QuestBook.Chapter readChapter(Reader reader) {
        return sanitize(QuestBook.GSON.fromJson(reader, QuestBook.Chapter.class));
    }

    /** Заменяет пропущенные в JSON списки и строки пустыми значениями. */
    public static QuestBook.Chapter sanitize(QuestBook.Chapter chapter) {
        if (chapter == null) {
            return null;
        }
        if (chapter.quests == null) chapter.quests = new ArrayList<>();
        if (chapter.group == null) chapter.group = "";
        if (chapter.title == null) chapter.title = chapter.id;
        if (chapter.icon == null) chapter.icon = "minecraft:book";
        if (chapter.regions == null) chapter.regions = new ArrayList<>();
        chapter.regions.removeIf(r -> r == null);
        for (QuestBook.Region region : chapter.regions) {
            if (region.title == null) region.title = "";
            if (region.fill == null) region.fill = "";
            if (region.borderItem == null) region.borderItem = "";
            if (region.bgItem == null) region.bgItem = "";
            if (region.bgTexture == null) region.bgTexture = "";
        }
        for (QuestBook.Quest quest : chapter.quests) {
            if (quest.title == null) quest.title = "";
            if (quest.subtitle == null) quest.subtitle = "";
            if (quest.icon == null) quest.icon = "minecraft:paper";
            if (quest.shape == null) quest.shape = "square";
            if (quest.description == null) quest.description = new ArrayList<>();
            if (quest.dependencies == null) quest.dependencies = new ArrayList<>();
            if (quest.tasks == null) quest.tasks = new ArrayList<>();
            if (quest.rewards == null) quest.rewards = new ArrayList<>();
            List<QuestBook.Task> tasks = quest.tasks;
            tasks.removeIf(t -> t == null);
            for (QuestBook.Task task : tasks) {
                if (task.type == null) task.type = "checkmark";
                if (task.title == null) task.title = "";
                if (task.dimension == null) task.dimension = "minecraft:overworld";
            }
            quest.rewards.removeIf(r -> r == null);
            for (QuestBook.Reward reward : quest.rewards) {
                if (reward.type == null) reward.type = "item";
            }
        }
        return chapter;
    }

    private static boolean valid(QuestBook.Chapter chapter, String source) {
        if (chapter == null || chapter.id == null || chapter.id.isEmpty()) {
            EuphoriaRealm.LOGGER.warn("[EuphoriaRealm] Глава без id в {}, пропускаю", source);
            return false;
        }
        return true;
    }
}
