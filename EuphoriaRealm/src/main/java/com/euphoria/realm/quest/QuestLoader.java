package com.euphoria.realm.quest;

import com.euphoria.realm.EuphoriaRealm;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Загрузка квестов.
 *
 * <ol>
 *   <li>Встроенные главы из ресурсов мода: {@code data/euphoriarealm/quests/index.json}
 *       перечисляет файлы глав в той же папке.</li>
 *   <li>Файлы {@code config/euphoriarealm/quests/*.json}: глава с тем же id
 *       заменяет встроенную, новая добавляется. Так сборку можно править
 *       без пересборки мода.</li>
 * </ol>
 */
public final class QuestLoader {

    private static final String BUILTIN_DIR = "/data/euphoriarealm/quests/";

    private QuestLoader() {
    }

    public static QuestBook load() {
        Map<String, QuestBook.Chapter> chapters = new LinkedHashMap<>();

        for (String file : builtinFiles()) {
            try (InputStream in = QuestLoader.class.getResourceAsStream(BUILTIN_DIR + file)) {
                if (in == null) {
                    EuphoriaRealm.LOGGER.warn("[EuphoriaRealm] Нет встроенного файла квестов {}", file);
                    continue;
                }
                put(chapters, readChapter(new java.io.InputStreamReader(in, StandardCharsets.UTF_8)), file);
            } catch (Exception e) {
                EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Ошибка в файле квестов {}", file, e);
            }
        }

        Path configDir = FabricLoader.getInstance().getConfigDir().resolve("euphoriarealm").resolve("quests");
        if (Files.isDirectory(configDir)) {
            try (Stream<Path> files = Files.list(configDir)) {
                files.filter(p -> p.getFileName().toString().endsWith(".json"))
                        .sorted()
                        .forEach(p -> {
                            try (Reader reader = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                                put(chapters, readChapter(reader), p.toString());
                            } catch (Exception e) {
                                EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Ошибка в файле квестов {}", p, e);
                            }
                        });
            } catch (IOException e) {
                EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Не удалось прочитать {}", configDir, e);
            }
        }

        QuestBook book = new QuestBook();
        book.chapters.addAll(chapters.values());
        book.chapters.sort(Comparator.comparingInt(c -> c.order));
        int quests = book.chapters.stream().mapToInt(c -> c.quests.size()).sum();
        EuphoriaRealm.LOGGER.info("[EuphoriaRealm] Загружено глав: {}, квестов: {}", book.chapters.size(), quests);
        return book;
    }

    private static String[] builtinFiles() {
        try (InputStream in = QuestLoader.class.getResourceAsStream(BUILTIN_DIR + "index.json")) {
            if (in == null) {
                return new String[0];
            }
            JsonArray array = JsonParser.parseReader(new java.io.InputStreamReader(in, StandardCharsets.UTF_8))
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

    private static QuestBook.Chapter readChapter(Reader reader) {
        QuestBook.Chapter chapter = QuestBook.GSON.fromJson(reader, QuestBook.Chapter.class);
        // Gson оставляет null для отсутствующих списков, если в JSON явно null.
        if (chapter.quests == null) {
            chapter.quests = new java.util.ArrayList<>();
        }
        for (QuestBook.Quest quest : chapter.quests) {
            if (quest.description == null) quest.description = new java.util.ArrayList<>();
            if (quest.dependencies == null) quest.dependencies = new java.util.ArrayList<>();
            if (quest.tasks == null) quest.tasks = new java.util.ArrayList<>();
            if (quest.rewards == null) quest.rewards = new java.util.ArrayList<>();
        }
        return chapter;
    }

    private static void put(Map<String, QuestBook.Chapter> chapters, QuestBook.Chapter chapter, String source) {
        if (chapter == null || chapter.id == null || chapter.id.isEmpty()) {
            EuphoriaRealm.LOGGER.warn("[EuphoriaRealm] Глава без id в {}, пропускаю", source);
            return;
        }
        chapters.put(chapter.id, chapter);
    }
}
