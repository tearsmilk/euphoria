package com.euphoria.realm;

import com.euphoria.realm.net.QuestPayloads;
import com.euphoria.realm.quest.QuestLoader;
import com.euphoria.realm.quest.QuestManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * EuphoriaRealm - сюжетный мод Euphoria. Первая часть: квестовая книга.
 */
public class EuphoriaRealm implements ModInitializer {

    public static final String MOD_ID = "euphoriarealm";
    public static final Logger LOGGER = LoggerFactory.getLogger("EuphoriaRealm");

    @Override
    public void onInitialize() {
        EuphoriaSuite.verify();
        com.euphoria.realm.item.ZlotieItems.register();
        QuestPayloads.register();

        ServerLifecycleEvents.SERVER_STARTED.register(QuestManager::onServerStarted);
        ServerLifecycleEvents.SERVER_STOPPING.register(QuestManager::onServerStopping);
        ServerTickEvents.END_SERVER_TICK.register(QuestManager::onServerTick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> QuestManager.onJoin(handler.player));

        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (source.getAttacker() instanceof ServerPlayerEntity player) {
                QuestManager.onKill(player, entity);
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(QuestPayloads.ActionPayload.ID, (payload, context) ->
                context.server().execute(() ->
                        QuestManager.onAction(context.player(), payload.action(), payload.questId(), payload.task())));

        ServerPlayNetworking.registerGlobalReceiver(QuestPayloads.EditPayload.ID, (payload, context) ->
                context.server().execute(() ->
                        QuestManager.onEdit(context.player(), payload.op(), payload.data())));

        // Команды доступны всем игрокам, не только операторам.
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("equests")
                        .then(CommandManager.literal("reload").executes(ctx -> {
                            QuestManager.reloadBook();
                            for (ServerPlayerEntity player : ctx.getSource().getServer().getPlayerManager().getPlayerList()) {
                                QuestManager.syncBook(player);
                                QuestManager.syncProgress(player);
                            }
                            ctx.getSource().sendFeedback(() -> Text.literal("Квесты перезагружены"), true);
                            return 1;
                        }))
                        .then(CommandManager.literal("folder").executes(ctx -> {
                            ctx.getSource().sendFeedback(() -> Text.literal("Квесты: "
                                    + QuestLoader.questsDir().toAbsolutePath()), false);
                            ctx.getSource().sendFeedback(() -> Text.literal("Резервные копии: "
                                    + QuestLoader.backupDir().toAbsolutePath()), false);
                            ctx.getSource().sendFeedback(() -> Text.literal("Прогресс игроков: "
                                    + QuestManager.progressFile()), false);
                            return 1;
                        }))
                        .then(CommandManager.literal("save").executes(ctx -> {
                            QuestManager.save();
                            ctx.getSource().sendFeedback(() -> Text.literal("Прогресс квестов сохранён"), false);
                            return 1;
                        }))
                        .then(CommandManager.literal("reset").executes(ctx -> {
                            QuestManager.reset(ctx.getSource().getPlayerOrThrow());
                            ctx.getSource().sendFeedback(() -> Text.literal("Прогресс квестов сброшен"), false);
                            return 1;
                        }))));

        LOGGER.info("[EuphoriaRealm] Загружен");
    }
}
