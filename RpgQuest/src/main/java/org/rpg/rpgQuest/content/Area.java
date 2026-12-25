package org.rpg.rpgQuest.content;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.settings.Sections;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 월드 안의 상자. 양쪽 끝의 블록까지 들어간다. */
public record Area(String world, int[] min, int[] max) {

    static List<Area> readAll(ConfigurationSection parent, String key) {
        List<Area> result = new ArrayList<>();
        for (Map<?, ?> raw : parent.getMapList(key)) result.add(read(Sections.fromMap(raw)));
        return List.copyOf(result);
    }

    private static Area read(ConfigurationSection section) {
        List<Integer> from = section.getIntegerList("from");
        List<Integer> to = section.getIntegerList("to");
        if (section.getString("world", "").isEmpty() || from.size() != 3 || to.size() != 3) {
            throw new IllegalArgumentException("구역은 {world: 월드, from: [x, y, z], to: [x, y, z]}로 적습니다");
        }
        int[] min = new int[3];
        int[] max = new int[3];
        for (int i = 0; i < 3; i++) {
            min[i] = Math.min(from.get(i), to.get(i));
            max[i] = Math.max(from.get(i), to.get(i));
        }
        return new Area(section.getString("world"), min, max);
    }

    public boolean contains(Location location) {
        if (!Yaml.isIn(location, world)) return false;
        int[] at = {location.getBlockX(), location.getBlockY(), location.getBlockZ()};
        for (int i = 0; i < 3; i++) if (at[i] < min[i] || at[i] > max[i]) return false;
        return true;
    }
}
