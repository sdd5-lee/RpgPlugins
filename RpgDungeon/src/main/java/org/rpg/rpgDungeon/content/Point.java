package org.rpg.rpgDungeon.content;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.settings.Sections;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 방 안의 한 점. 맵에 있는 원본의 좌표다. 월드는 방의 구역에 적혀 있다. */
public record Point(double x, double y, double z, float yaw, float pitch) {

    /** 적지 않았으면 null. */
    static Point read(ConfigurationSection parent, String key) {
        if (!parent.contains(key)) return null;
        ConfigurationSection section = parent.getConfigurationSection(key);
        if (section == null || !section.isSet("x") || !section.isSet("y") || !section.isSet("z")) {
            throw new IllegalArgumentException(key + "에는 x, y, z가 필요합니다");
        }
        return new Point(section.getDouble("x"), section.getDouble("y"), section.getDouble("z"), (float) section.getDouble("yaw"), (float) section.getDouble("pitch"));
    }

    /** {@code [[x, y, z], ...]} */
    static List<Point> readAll(ConfigurationSection section, String key) {
        List<Point> result = new ArrayList<>();
        for (Object raw : Sections.list(section, key)) {
            if (!(raw instanceof List<?> list) || list.size() != 3 || !(list.get(0) instanceof Number x) || !(list.get(1) instanceof Number y) || !(list.get(2) instanceof Number z)) {
                throw new IllegalArgumentException(key + "의 자리는 [x, y, z]로 적습니다: " + raw);
            }
            result.add(new Point(x.doubleValue(), y.doubleValue(), z.doubleValue(), 0, 0));
        }
        return List.copyOf(result);
    }

    public static Point of(Location location) {
        return new Point(round(location.getX()), round(location.getY()), round(location.getZ()), Math.round(location.getYaw()), Math.round(location.getPitch()));
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("x", Sections.compact(x));
        result.put("y", Sections.compact(y));
        result.put("z", Sections.compact(z));
        if (yaw != 0) result.put("yaw", Sections.compact(yaw));
        if (pitch != 0) result.put("pitch", Sections.compact(pitch));
        return result;
    }

    public List<Number> toList() {
        return List.of(Sections.compact(x), Sections.compact(y), Sections.compact(z));
    }

    public String describe() {
        return (int) Math.floor(x) + ", " + (int) Math.floor(y) + ", " + (int) Math.floor(z);
    }
}
