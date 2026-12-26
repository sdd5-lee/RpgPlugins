package org.rpg.rpgHud;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.settings.Sections;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** config.yml의 값. */
public record HudSettings(Pack pack, boolean playerBar, boolean expBar, boolean inventoryMenu, List<Shortcut> shortcuts, boolean buffIcons, boolean buffNotice,
                          boolean monsterBar, int monsterBarSeconds, boolean targetBar, int lookRange, int targetSeconds) {

    /** 편의 메뉴의 버튼을 적는 곳. */
    public static final String SHORTCUTS = "menu";
    private static final int MAX_SHORTCUTS = 28;

    public static final String DEFAULT_MESSAGE = "체력바와 버프 그림이 들어 있습니다. 받아 주세요!";

    /**
     * @param address 유저가 받을 이 서버의 주소와 포트. 비어 있으면 유저가 접속할 때 쓴 것
     * @param url     다른 곳에 올린 파일의 주소. 비어 있으면 이 서버가 내려 준다
     */
    public record Pack(boolean send, boolean required, String address, String url, String message) {
    }

    /**
     * 편의 메뉴의 버튼.
     *
     * @param command  누른 유저가 실행할 명령어. 앞의 /는 뺀다
     * @param icon     리소스팩의 그림 이름. 없으면 material로 보인다
     * @param material 리소스팩을 받지 않은 유저에게 보일 아이템
     */
    public record Shortcut(String name, String command, String icon, Material material, List<String> lore) {
    }

    /** @param problems 잘못된 값의 설명을 받는다. 그 값은 기본값을 쓴다 */
    public static HudSettings read(ConfigurationSection yaml, Consumer<String> problems) {
        return new HudSettings(
                new Pack(yaml.getBoolean("pack.send", true), yaml.getBoolean("pack.required", false),
                        address(yaml.getString("pack.address", "").strip(), problems),
                        url(yaml.getString("pack.url", "").strip(), problems),
                        yaml.getString("pack.message", DEFAULT_MESSAGE)),
                yaml.getBoolean("player-bar", true), yaml.getBoolean("exp-bar", true), yaml.getBoolean("inventory-menu", true),
                shortcuts(yaml, problems), yaml.getBoolean("buff-icons", true), yaml.getBoolean("buff-notice", true),
                yaml.getBoolean("monster-bar.enabled", true), number(yaml, "monster-bar.seconds", 10, 1, 600, problems),
                yaml.getBoolean("target-bar.enabled", true), number(yaml, "target-bar.look-range", 24, 0, 64, problems),
                number(yaml, "target-bar.seconds", 6, 0, 600, problems));
    }

    private static List<Shortcut> shortcuts(ConfigurationSection yaml, Consumer<String> problems) {
        List<Shortcut> result = new ArrayList<>();
        int number = 0;
        for (Map<?, ?> raw : yaml.getMapList(SHORTCUTS)) {
            ConfigurationSection entry = Sections.fromMap(raw);
            String where = SHORTCUTS + "의 " + ++number + "번째: ";
            String command = entry.getString("command", "").strip().replaceFirst("^/", "");
            Material material = Material.matchMaterial(entry.getString("material", "PAPER"));
            if (command.isEmpty()) problems.accept(where + "command에 실행할 명령어를 적어야 합니다.");
            else if (material == null || !material.isItem() || material.isAir()) problems.accept(where + "material에 없는 아이템이 적혀 있습니다: " + entry.getString("material"));
            else result.add(new Shortcut(entry.getString("name", command), command, entry.getString("icon", ""), material, entry.getStringList("lore")));
        }
        if (result.size() <= MAX_SHORTCUTS) return List.copyOf(result);
        problems.accept(SHORTCUTS + ": 버튼은 " + MAX_SHORTCUTS + "개까지 보입니다.");
        return List.copyOf(result.subList(0, MAX_SHORTCUTS));
    }

    private static String address(String text, Consumer<String> problems) {
        if (text.isEmpty() || text.matches("[A-Za-z0-9.-]+:\\d{1,5}")) return text;
        problems.accept("pack.address: play.example.com:25565처럼 주소와 포트만 적어야 해서 쓰지 않습니다: " + text);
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
