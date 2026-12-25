package org.farmPlugin.teamPlugin;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.farmPlugin.teamPlugin.api.FinderTarget;
import org.farmPlugin.teamPlugin.party.PartySettings;

import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/** config.yml을 읽는다. 잘못된 숫자는 기본값을 쓰고, 잘못된 모집 목적은 건너뛴다. */
final class ConfigReader {

    /** 점수판 한 화면에 들어가는 줄 수. */
    private static final int SIDEBAR_LINES = 15;
    private static final int MAX_SECONDS = 86_400;

    private final FileConfiguration config;
    private final Logger logger;

    ConfigReader(FileConfiguration config, Logger logger) {
        this.config = config;
        this.logger = logger;
    }

    PartySettings settings() {
        return new PartySettings(
                number("party.max-size", 8, 2, SIDEBAR_LINES),
                number("party.seat-seconds", 300, 1, MAX_SECONDS) * 1000L,
                number("party.leader-transfer-seconds", 60, 1, MAX_SECONDS) * 1000L,
                number("party.request-seconds", 60, 1, MAX_SECONDS) * 1000L,
                number("finder.note-length", 30, 0, 200));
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
            int minSize = config.getInt(path + ".min-size", 2);
            if (name.isBlank()) {
                logger.warning(path + ": name이 없어 건너뜁니다.");
            } else if (icon == null || !icon.isItem() || icon.isAir()) {
                logger.warning(path + ": icon이 아이템 이름이 아니어서 건너뜁니다: " + config.getString(path + ".icon"));
            } else if (minSize < 2 || minSize > maxSize) {
                logger.warning(path + ": min-size는 2부터 " + maxSize + "까지여야 해서 건너뜁니다: " + minSize);
            } else {
                result.add(new FinderTarget(id, name, icon, minSize));
            }
        }
        return result;
    }

    private int number(String path, int fallback, int min, int max) {
        if (config.isInt(path) && config.getInt(path) >= min && config.getInt(path) <= max) return config.getInt(path);
        logger.warning(path + ": " + min + "부터 " + max + "까지의 숫자여야 해서 기본값 " + fallback + "을 씁니다: " + config.get(path));
        return fallback;
    }
}
