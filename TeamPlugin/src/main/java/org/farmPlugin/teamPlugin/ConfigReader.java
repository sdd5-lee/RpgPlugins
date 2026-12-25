package org.farmPlugin.teamPlugin;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.farmPlugin.teamPlugin.api.FinderTarget;
import org.farmPlugin.teamPlugin.party.PartySettings;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** config.yml을 읽는다. 잘못된 숫자는 기본값을 쓰고, 잘못된 모집 목적은 건너뛴다. */
final class ConfigReader {

    /** 점수판 한 화면에 들어가는 줄 수. */
    static final int SIDEBAR_LINES = 15;
    static final int MIN_SIZE = 2;
    static final int MAX_SECONDS = 86_400;
    static final int MAX_NOTE = 200;

    private final ConfigurationSection config;
    private final Consumer<String> problems;

    /** @param problems 잘못된 값의 설명을 받는다 */
    ConfigReader(ConfigurationSection config, Consumer<String> problems) {
        this.config = config;
        this.problems = problems;
    }

    PartySettings settings() {
        return new PartySettings(
                number("party.max-size", 8, MIN_SIZE, SIDEBAR_LINES),
                number("party.seat-seconds", 300, 1, MAX_SECONDS) * 1000L,
                number("party.leader-transfer-seconds", 60, 1, MAX_SECONDS) * 1000L,
                number("party.request-seconds", 60, 1, MAX_SECONDS) * 1000L,
                number("finder.note-length", 30, 0, MAX_NOTE));
    }

    boolean sidebarEnabled() {
        return config.getBoolean("sidebar.enabled", true);
    }

    List<FinderTarget> targets(int maxSize) {
        List<FinderTarget> result = new ArrayList<>();
        ConfigurationSection section = config.getConfigurationSection("finder.targets");
        if (section == null) return result;
        for (String id : section.getKeys(false)) {
            String path = "finder.targets." + id;
            String name = config.getString(path + ".name", "");
            Material icon = Material.matchMaterial(config.getString(path + ".icon", ""));
            int minSize = config.getInt(path + ".min-size", MIN_SIZE);
            if (name.isBlank()) {
                problems.accept(path + ": name이 없어 건너뜁니다.");
            } else if (icon == null || !icon.isItem() || icon.isAir()) {
                problems.accept(path + ": icon이 아이템 이름이 아니어서 건너뜁니다: " + config.getString(path + ".icon"));
            } else if (minSize < MIN_SIZE || minSize > maxSize) {
                problems.accept(path + ": min-size는 " + MIN_SIZE + "부터 " + maxSize + "까지여야 해서 건너뜁니다: " + minSize);
            } else {
                result.add(new FinderTarget(id, name, icon, minSize));
            }
        }
        return result;
    }

    private int number(String path, int fallback, int min, int max) {
        if (!config.isSet(path)) return fallback;
        if (config.isInt(path) && config.getInt(path) >= min && config.getInt(path) <= max) return config.getInt(path);
        problems.accept(path + ": " + min + "부터 " + max + "까지의 숫자여야 해서 기본값 " + fallback + "을 씁니다: " + config.get(path));
        return fallback;
    }
}
