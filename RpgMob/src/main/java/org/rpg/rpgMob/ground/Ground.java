package org.rpg.rpgMob.ground;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgMob.content.Drop;
import org.rpg.rpgMob.content.Yaml;

import java.util.ArrayList;
import java.util.List;

/**
 * 사냥터.
 *
 * @param area  아직 정하지 않았으면 null
 * @param spots 몬스터가 나오는 자리
 * @param drops 이 사냥터의 일반 몬스터가 모두 떨어뜨리는 것
 */
public record Ground(String id, String name, int minLevel, int maxLevel, int baseMobs, int mobsPerPlayer, int mobLimit,
                     Area area, List<Spot> spots, List<Drop> drops) {

    public Ground {
        spots = List.copyOf(spots);
        drops = List.copyOf(drops);
    }

    /** 블록 좌표로 정한 상자. 양쪽 끝의 블록도 들어간다. */
    public record Area(String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

        boolean contains(Location location) {
            int x = location.getBlockX();
            int y = location.getBlockY();
            int z = location.getBlockZ();
            return location.getWorld() != null && location.getWorld().getName().equals(world)
                    && x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }

    /** 안에 있는 유저 수에 따라 동시에 나올 수 있는 일반 몬스터의 수. */
    public int mobCap(int players) {
        return Math.min(mobLimit, baseMobs + mobsPerPlayer * Math.max(0, players - 1));
    }

    public boolean contains(Location location) {
        return area != null && area.contains(location);
    }

    public static Ground read(String id, ConfigurationSection section) {
        int[] levels = Yaml.levels(section);
        ConfigurationSection mobs = section.getConfigurationSection("max-mobs");
        if (mobs == null) throw new IllegalArgumentException("max-mobs 항목이 없습니다");
        return new Ground(id, section.getString("name", id), levels[0], levels[1],
                whole(mobs, "base"), whole(mobs, "per-player"), whole(mobs, "limit"),
                area(section.getConfigurationSection("area")), spots(section.getConfigurationSection("spots")), Drop.parseAll(section.getList("drops")));
    }

    private static List<Spot> spots(ConfigurationSection section) {
        List<Spot> spots = new ArrayList<>();
        if (section == null) return spots;
        for (String id : section.getKeys(false)) {
            ConfigurationSection spot = section.getConfigurationSection(id);
            if (spot == null) throw new IllegalArgumentException("spots의 " + id + ": 항목의 형식이 잘못되었습니다");
            try {
                spots.add(Spot.read(id, spot));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("spots의 " + id + ": " + e.getMessage(), e);
            }
        }
        return spots;
    }

    private static int whole(ConfigurationSection section, String key) {
        if (!(section.get(key) instanceof Integer value) || value < 0) throw new IllegalArgumentException("max-mobs의 " + key + "에는 0 이상의 정수가 필요합니다");
        return value;
    }

    private static Area area(ConfigurationSection section) {
        if (section == null) return null;
        String world = section.getString("world", "");
        List<Integer> from = section.getIntegerList("from");
        List<Integer> to = section.getIntegerList("to");
        if (world.isEmpty() || from.size() != 3 || to.size() != 3) {
            throw new IllegalArgumentException("area에는 world와 from: [x, y, z], to: [x, y, z]가 필요합니다");
        }
        return new Area(world, Math.min(from.get(0), to.get(0)), Math.min(from.get(1), to.get(1)), Math.min(from.get(2), to.get(2)),
                Math.max(from.get(0), to.get(0)), Math.max(from.get(1), to.get(1)), Math.max(from.get(2), to.get(2)));
    }
}
