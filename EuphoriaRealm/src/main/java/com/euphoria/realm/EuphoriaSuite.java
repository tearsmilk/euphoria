package com.euphoria.realm;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Проверка целостности сборки Euphoria на уровне кода.
 *
 * <p>Кастомные моды Euphoria работают только все вместе. Проверка не смотрит
 * на id или название мода: для каждого обязательного мода загружается его
 * класс {@code EuphoriaSuite}, вызывается {@code handshake} со случайным
 * запросом, и ответ сверяется с ожидаемым. Ответить правильно может только
 * настоящий код Euphoria (он знает общий ключ сборки). Нет класса, другой
 * код или неверный ответ - запуск прерывается.
 *
 * <p>Такой же класс лежит в каждом моде Euphoria, с общим {@link #KEY}.
 * Новому моду: скопировать класс, поменять {@link #ID} и {@link #REQUIRED},
 * вызвать {@link #verify()} первой строкой точки входа и добавить
 * новый мод в {@link #REQUIRED} остальных модов.
 */
public final class EuphoriaSuite {

    /** Общий ключ сборки, одинаковый во всех модах Euphoria. */
    private static final String KEY = "ea2876176e4f09bf17120b61cd6041bf0c80bacc26ae9b41";

    /** Этот мод. */
    public static final String ID = "euphoriarealm";

    /**
     * Обязательные моды: класс проверки, его ID и сторона:
     * "*" - везде, "client" - только в клиенте игры (клиентские моды на сервер не ставятся).
     */
    private static final String[][] REQUIRED = {
            {"com.euphoria.client.EuphoriaSuite", "euphoriaclient", "client"},
    };

    private EuphoriaSuite() {
    }

    /** Ответ на запрос проверки. Вызывается другими модами Euphoria через reflection. */
    public static String handshake(String challenge) {
        return sign(ID, challenge);
    }

    private static String sign(String id, String challenge) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((KEY + "|" + id + "|" + challenge).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public static void verify() {
        boolean client = FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT;
        SecureRandom random = new SecureRandom();
        List<String> broken = new ArrayList<>();
        for (String[] entry : REQUIRED) {
            String side = entry[2];
            boolean needed = "*".equals(side) || ("client".equals(side) && client) || ("server".equals(side) && !client);
            if (!needed) {
                continue;
            }
            byte[] bytes = new byte[16];
            random.nextBytes(bytes);
            String challenge = HexFormat.of().formatHex(bytes);
            String expected = sign(entry[1], challenge);
            try {
                Class<?> other = Class.forName(entry[0], true, EuphoriaSuite.class.getClassLoader());
                Method handshake = other.getMethod("handshake", String.class);
                Object answer = handshake.invoke(null, challenge);
                if (!expected.equals(answer)) {
                    broken.add(entry[1] + " (неверный ответ проверки)");
                }
            } catch (ClassNotFoundException e) {
                broken.add(entry[1] + " (мод не установлен)");
            } catch (Throwable e) {
                broken.add(entry[1] + " (повреждён: " + e.getClass().getSimpleName() + ")");
            }
        }
        if (!broken.isEmpty()) {
            throw new IllegalStateException("Сборка Euphoria неполная: EuphoriaRealm не может работать без "
                    + String.join(", ", broken)
                    + ". Кастомные моды Euphoria работают только все вместе.");
        }
    }
}
