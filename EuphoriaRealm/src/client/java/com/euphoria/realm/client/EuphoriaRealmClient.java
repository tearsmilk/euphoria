package com.euphoria.realm.client;

import com.euphoria.realm.EuphoriaRealm;
import com.euphoria.realm.net.QuestPayloads;
import com.euphoria.realm.quest.PlayerProgress;
import com.euphoria.realm.quest.QuestBook;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Клиент EuphoriaRealm: клавиша книги квестов (G) и приём данных с сервера.
 */
public class EuphoriaRealmClient implements ClientModInitializer {

    public static final KeyBinding.Category CATEGORY =
            KeyBinding.Category.create(Identifier.of(EuphoriaRealm.MOD_ID, "main"));

    public static KeyBinding openQuests;

    /** Данные, полученные с сервера. */
    public static QuestBook book = new QuestBook();
    public static PlayerProgress progress = new PlayerProgress();

    @Override
    public void onInitializeClient() {
        openQuests = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.euphoriarealm.quests", GLFW.GLFW_KEY_G, CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openQuests.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    client.setScreen(new QuestBookScreen());
                }
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(QuestPayloads.BookPayload.ID, (payload, context) -> {
            try {
                QuestBook parsed = QuestBook.GSON.fromJson(payload.json(), QuestBook.class);
                book = parsed != null ? parsed : new QuestBook();
            } catch (Exception e) {
                EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Не удалось разобрать книгу квестов", e);
            }
            if (context.client().currentScreen instanceof QuestBookScreen screen) {
                screen.onDataChanged();
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(QuestPayloads.ProgressPayload.ID, (payload, context) -> {
            try {
                PlayerProgress parsed = QuestBook.GSON.fromJson(payload.json(), PlayerProgress.class);
                progress = parsed != null ? parsed : new PlayerProgress();
            } catch (Exception e) {
                EuphoriaRealm.LOGGER.error("[EuphoriaRealm] Не удалось разобрать прогресс квестов", e);
            }
            if (context.client().currentScreen instanceof QuestBookScreen screen) {
                screen.onDataChanged();
            }
        });

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            book = new QuestBook();
            progress = new PlayerProgress();
        });
    }

    public static void sendEdit(String op, String data) {
        ClientPlayNetworking.send(new QuestPayloads.EditPayload(op, data));
    }

    public static void sendAction(String action, String questId, int task) {
        ClientPlayNetworking.send(new QuestPayloads.ActionPayload(action, questId, task));
    }
}
