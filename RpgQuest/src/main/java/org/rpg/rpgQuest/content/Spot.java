package org.rpg.rpgQuest.content;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;

/** 한 점과 그 둘레. 도착 지점으로 쓸 때는 반지름을 보지 않는다. */
public record Spot(String world, double x, double y, double z, float yaw, float pitch, double radius) {

    /** 적지 않았으면 null. 아직 맵이 없다는 뜻이다. */
    public static Spot read(ConfigurationSection parent, String key, double defaultRadius) {
        if (!parent.contains(key)) return null;
        ConfigurationSection section = parent.getConfigurationSection(key);
        if (section == null) throw new IllegalArgumentException(key + "에는 world, x, y, z가 필요합니다");
        String world = section.getString("world", "");
        if (world.isEmpty() || !section.isSet("x") || !section.isSet("y") || !section.isSet("z")) {
            throw new IllegalArgumentException(key + "에는 world, x, y, z가 필요합니다");
        }
        double radius = section.getDouble("radius", defaultRadius);
        if (!(radius > 0)) throw new IllegalArgumentException("radius는 0보다 커야 합니다");
        return new Spot(world, section.getDouble("x"), section.getDouble("y"), section.getDouble("z"),
                (float) section.getDouble("yaw"), (float) section.getDouble("pitch"), radius);
    }

    public static void write(ConfigurationSection parent, String key, Location location, double radius) {
        parent.set(key, null);
        ConfigurationSection section = parent.createSection(key);
        section.set("world", location.getWorld().getName());
        section.set("x", round(location.getX()));
        section.set("y", round(location.getY()));
        section.set("z", round(location.getZ()));
        section.set("yaw", round(location.getYaw()));
        section.set("pitch", round(location.getPitch()));
        section.set("radius", radius);
    }

    private static double round(double value) {
        return Math.round(value * 100) / 100.0;
    }

    public boolean contains(Location location) {
        if (!Yaml.isIn(location, world)) return false;
        double dx = location.getX() - x;
        double dy = location.getY() - y;
        double dz = location.getZ() - z;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    /** 월드가 없으면 null. */
    public Location toLocation() {
        World found = Bukkit.getWorld(world);
        return found == null ? null : new Location(found, x, y, z, yaw, pitch);
    }

    /** 화면에 보여 줄 좌표. */
    public String describe() {
        return world + " " + (int) Math.floor(x) + ", " + (int) Math.floor(y) + ", " + (int) Math.floor(z);
    }
}
