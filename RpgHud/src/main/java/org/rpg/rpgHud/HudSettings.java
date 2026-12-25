package org.rpg.rpgHud;

import org.bukkit.configuration.ConfigurationSection;

import java.net.URI;
import java.util.function.Consumer;

/** config.yml의 값. */
public record HudSettings(Pack pack, boolean playerBar, boolean buffIcons, boolean buffNotice,
                          boolean monsterBar, int monsterBarSeconds, boolean targetBar, int lookRange, int targetSeconds) {

    public static final int DEFAULT_PORT = 25566;
    public static final String DEFAULT_MESSAGE = "체력바와 버프 그림이 들어 있습니다. 받아 주세요!";

    /**
     * @param address 유저가 받을 주소. 비어 있으면 접속할 때 적은 주소
     * @param url     다른 곳에 올린 파일의 주소. 비어 있으면 이 서버가 내려 준다
     */
    public record Pack(boolean send, boolean required, int port, String address, String url, String message) {
    }

    /** @param problems 잘못된 값의 설명을 받는다. 그 값은 기본값을 쓴다 */
    public static HudSettings read(ConfigurationSection yaml, Consumer<String> problems) {
        return new HudSettings(
                new Pack(yaml.getBoolean("pack.send", true), yaml.getBoolean("pack.required", false),
                        number(yaml, "pack.port", DEFAULT_PORT, 1, 65535, problems),
                        address(yaml.getString("pack.address", "").strip(), problems),
                        url(yaml.getString("pack.url", "").strip(), problems),
                        yaml.getString("pack.message", DEFAULT_MESSAGE)),
                yaml.getBoolean("player-bar", true), yaml.getBoolean("buff-icons", true), yaml.getBoolean("buff-notice", true),
                yaml.getBoolean("monster-bar.enabled", true), number(yaml, "monster-bar.seconds", 10, 1, 600, problems),
                yaml.getBoolean("target-bar.enabled", true), number(yaml, "target-bar.look-range", 24, 0, 64, problems),
                number(yaml, "target-bar.seconds", 6, 0, 600, problems));
    }

    private static String address(String text, Consumer<String> problems) {
        if (text.isEmpty() || text.matches("[A-Za-z0-9.-]+")) return text;
        problems.accept("pack.address: 포트와 http:// 없이 주소만 적어야 해서 쓰지 않습니다: " + text);
        return "";
    }

    private static String url(String text, Consumer<String> problems) {
        if (text.isEmpty()) return text;
        try {
            URI uri = URI.create(text);
            if (uri.getHost() != null && ("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) return text;
        } catch (IllegalArgumentException ignored) {
            // 아래에서 알린다
        }
        problems.accept("pack.url: http:// 나 https:// 로 시작하는 주소가 아니어서 쓰지 않습니다: " + text);
        return "";
    }

    private static int number(ConfigurationSection yaml, String path, int fallback, int min, int max, Consumer<String> problems) {
        if (!yaml.isSet(path)) return fallback;
        if (yaml.isInt(path) && yaml.getInt(path) >= min && yaml.getInt(path) <= max) return yaml.getInt(path);
        problems.accept(path + ": " + min + "부터 " + max + "까지의 숫자여야 해서 기본값 " + fallback + "을 씁니다: " + yaml.get(path));
        return fallback;
    }
}
