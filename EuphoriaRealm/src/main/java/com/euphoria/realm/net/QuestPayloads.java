package com.euphoria.realm.net;

import com.euphoria.realm.EuphoriaRealm;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/**
 * Пакеты квестовой книги. Данные передаются JSON-строкой: объём маленький,
 * а формат совпадает с файлами квестов и прогресса.
 */
public final class QuestPayloads {

    /** Предел длины JSON в пакете (символов). */
    private static final int MAX_JSON = 1 << 20;

    private QuestPayloads() {
    }

    /** Сервер -> клиент: описание всех глав и квестов. */
    public record BookPayload(String json) implements CustomPayload {
        public static final Id<BookPayload> ID = new Id<>(Identifier.of(EuphoriaRealm.MOD_ID, "book"));
        public static final PacketCodec<RegistryByteBuf, BookPayload> CODEC =
                PacketCodec.tuple(PacketCodecs.string(MAX_JSON), BookPayload::json, BookPayload::new);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Сервер -> клиент: прогресс этого игрока. */
    public record ProgressPayload(String json) implements CustomPayload {
        public static final Id<ProgressPayload> ID = new Id<>(Identifier.of(EuphoriaRealm.MOD_ID, "progress"));
        public static final PacketCodec<RegistryByteBuf, ProgressPayload> CODEC =
                PacketCodec.tuple(PacketCodecs.string(MAX_JSON), ProgressPayload::json, ProgressPayload::new);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /**
     * Клиент -> сервер: действие в книге.
     * {@code action}: check (отметить задачу), submit (сдать предметы), claim (забрать награду).
     */
    public record ActionPayload(String action, String questId, int task) implements CustomPayload {
        public static final Id<ActionPayload> ID = new Id<>(Identifier.of(EuphoriaRealm.MOD_ID, "action"));
        public static final PacketCodec<RegistryByteBuf, ActionPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.string(32), ActionPayload::action,
                PacketCodecs.string(256), ActionPayload::questId,
                PacketCodecs.VAR_INT, ActionPayload::task,
                ActionPayload::new);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /**
     * Клиент -> сервер: правка из редактора.
     * {@code op}: save_chapter (data - JSON главы), delete_chapter (data - id главы).
     */
    public record EditPayload(String op, String data) implements CustomPayload {
        public static final Id<EditPayload> ID = new Id<>(Identifier.of(EuphoriaRealm.MOD_ID, "edit"));
        public static final PacketCodec<RegistryByteBuf, EditPayload> CODEC = PacketCodec.tuple(
                PacketCodecs.string(32), EditPayload::op,
                PacketCodecs.string(MAX_JSON), EditPayload::data,
                EditPayload::new);

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(EditPayload.ID, EditPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BookPayload.ID, BookPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ProgressPayload.ID, ProgressPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ActionPayload.ID, ActionPayload.CODEC);
    }
}
