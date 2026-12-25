package org.rpg.rpgMob.content;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Map;
import java.util.TreeMap;

/** 레벨마다 다음 레벨까지 필요한 경험치. */
public final class ExpTable {

    private final Map<Integer, Long> needed;

    private ExpTable(Map<Integer, Long> needed) {
        this.needed = needed;
    }

    /** @throws IllegalArgumentException 1부터 빠진 레벨이 있거나 값이 잘못되면 */
    public static ExpTable read(ConfigurationSection config) {
        Map<Integer, Long> needed = new TreeMap<>();
        for (String key : config.getKeys(false)) {
            int level;
            try {
                level = Integer.parseInt(key);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("levels.yml에는 레벨을 숫자로 적습니다: " + key);
            }
            needed.put(level, (long) Yaml.number(config, key, 1));
        }
        if (needed.isEmpty()) throw new IllegalArgumentException("levels.yml이 비어 있습니다");
        for (int level = 1; level <= needed.size(); level++) {
            if (!needed.containsKey(level)) throw new IllegalArgumentException("levels.yml에 " + level + "레벨이 없습니다");
        }
        return new ExpTable(needed);
    }

    /** 더 오를 수 없는 레벨이면 0. */
    public long needed(int level) {
        return needed.getOrDefault(level, 0L);
    }
}
