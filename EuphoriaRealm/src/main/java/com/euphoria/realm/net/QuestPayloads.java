package com.euphoria.realm.net;

import com.euphoria.realm.EuphoriaRealm;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Пакеты квестовой книги. Данные передаются JSON-строкой: объём маленький,
 * а формат совпадает с файлами квестов и прогресса.
 */
public final class QuestPayloads {

    /** Предел длины JSON в пакете (символов). */
    private static final int MAX_JSON = 1 << 20;

    private QuestPayloads() {
    }

    /**
     * Сервер -> клиент: описание всех глав и квестов.
     *
     * <p>Книга крупная (сотни квестов) и в сыром JSON легко превышает лимит одного
     * custom-payload пакета (1 MiB). Поэтому по сети она передаётся сжатой (gzip)
     * как байтовый массив, а внутри записи остаётся обычной JSON-строкой - код,
     * который её собирает и разбирает, не меняется.
     */
    public record BookPayload(String json) implements CustomPayload {
        public static final Id<BookPayload> ID = new Id<>(Identifier.of(EuphoriaRealm.MOD_ID, "book"));
        public static final PacketCodec<ByteBuf, BookPayload> CODEC =
                PacketCodecs.BYTE_ARRAY.xmap(
                        bytes -> new BookPayload(gunzip(bytes)),
                        payload -> gzip(payload.json()));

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

    /** Сжать строку gzip-ом для передачи книги. */
    private static byte[] gzip(String text) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            gz.write(text.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new EncoderException("Не удалось сжать книгу квестов", e);
        }
        return out.toByteArray();
    }

    /** Распаковать gzip-книгу обратно в JSON-строку. */
    private static String gunzip(byte[] data) {
        try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(data))) {
            return new String(gz.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DecoderException("Не удалось распаковать книгу квестов", e);
        }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().register(EditPayload.ID, EditPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(BookPayload.ID, BookPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ProgressPayload.ID, ProgressPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ActionPayload.ID, ActionPayload.CODEC);
    }
}
