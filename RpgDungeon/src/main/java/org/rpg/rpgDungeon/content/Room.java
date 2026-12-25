package org.rpg.rpgDungeon.content;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 던전 하나가 쓰는 공간. 맵에 지은 원본을 파티마다 복사해서 쓴다.
 * 구역을 정하지 않았거나 맵에 그 자리가 없으면 가운데가 (0, 65, 0)인 둥근 돌 방을 만든다.
 *
 * @param entrance 들어왔을 때 서는 자리. 구역은 있는데 정하지 않았으면 null
 * @param center   보스가 나오는 자리. 구역은 있는데 정하지 않았으면 null
 * @param spots    기믹과 퍼즐이 이름으로 찾는 자리들
 */
public record Room(String id, String name, Layout layout, Point entrance, Point center, Map<String, List<Point>> spots) {

    /** 한 변의 최대 길이. 이보다 크면 옆 공간과 겹친다. */
    public static final int MAX_SIZE = 512;
    public static final int FLOOR = 64;
    private static final int WALL = 8;
    private static final Point ROUND_CENTER = new Point(0.5, FLOOR + 1, 0.5, 0, 0);

    /**
     * 블록의 배치. 이것이 같으면 이미 만들어 둔 공간을 다시 쓸 수 있다.
     *
     * @param world 원본이 있는 월드. 만들어 쓰는 둥근 방이면 null
     * @param radius 둥근 방의 반지름
     */
    public record Layout(String world, int radius, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

        static Layout round(int radius) {
            return new Layout(null, radius, -radius - 1, FLOOR - 1, -radius - 1, radius + 1, FLOOR + WALL, radius + 1);
        }

        public boolean generated() {
            return world == null;
        }

        public boolean contains(double x, double y, double z) {
            return x >= minX && x < maxX + 1 && y >= minY && y < maxY + 1 && z >= minZ && z < maxZ + 1;
        }

        boolean contains(Point point) {
            return contains(point.x(), point.y(), point.z());
        }
    }

    static Room read(String id, ConfigurationSection section) {
        int radius = Yaml.whole(section, "radius", 22, 8, 60);
        ConfigurationSection area = section.getConfigurationSection("area");
        Layout layout = area == null ? Layout.round(radius) : readArea(area, radius);
        Point entrance = Point.read(section, "entrance");
        Point center = Point.read(section, "center");
        if (layout.generated()) {
            if (entrance == null) entrance = roundEntrance(radius);
            if (center == null) center = ROUND_CENTER;
        }
        Map<String, List<Point>> spots = new LinkedHashMap<>();
        ConfigurationSection groups = section.getConfigurationSection("spots");
        if (groups != null) for (String name : groups.getKeys(false)) spots.put(name, Point.readAll(groups, name));
        return new Room(id, Yaml.text(section, "name"), layout, entrance, center, Map.copyOf(spots));
    }

    private static Point roundEntrance(int radius) {
        return new Point(0.5, FLOOR + 1, radius - 2.5, 180, 0);
    }

    /** 맵 대신 쓰는 둥근 돌 방. 자리의 좌표는 맵의 것이라 쓰지 않는다. */
    public Room withoutMap() {
        return new Room(id, name, Layout.round(layout.radius()), roundEntrance(layout.radius()), ROUND_CENTER, Map.of());
    }

    private static Layout readArea(ConfigurationSection section, int radius) {
        List<Integer> from = section.getIntegerList("from");
        List<Integer> to = section.getIntegerList("to");
        String world = section.getString("world", "");
        if (world.isEmpty() || from.size() != 3 || to.size() != 3) throw new IllegalArgumentException("구역은 {world: 월드, from: [x, y, z], to: [x, y, z]}로 적습니다");
        int[] min = new int[3];
        int[] max = new int[3];
        for (int i = 0; i < 3; i++) {
            min[i] = Math.min(from.get(i), to.get(i));
            max[i] = Math.max(from.get(i), to.get(i));
        }
        if (max[0] - min[0] >= MAX_SIZE || max[2] - min[2] >= MAX_SIZE) throw new IllegalArgumentException("방의 한 변은 " + MAX_SIZE + "블록보다 작아야 합니다");
        return new Layout(world, radius, min[0], min[1], min[2], max[0], max[1], max[2]);
    }

    /**
     * 고치는 중인 방의 구역 안인지 본다.
     *
     * @throws IllegalArgumentException 구역 밖이면
     */
    public static void requireInside(ConfigurationSection room, Location location) {
        ConfigurationSection area = room.getConfigurationSection("area");
        if (area == null) throw new IllegalArgumentException("구역을 먼저 정해 주세요.");
        Layout layout = readArea(area, 0);
        if (!location.getWorld().getName().equals(layout.world())) throw new IllegalArgumentException("이 방의 구역이 있는 월드에서 정해 주세요: " + layout.world());
        if (!layout.contains(location.getX(), location.getY(), location.getZ())) throw new IllegalArgumentException("이 방의 구역 밖입니다. 구역 안에서 정해 주세요.");
    }

    /** 아직 쓸 수 없는 이유. 쓸 수 있으면 null. */
    public String problem() {
        if (entrance == null) return "들어오는 자리를 정하지 않았습니다";
        if (center == null) return "가운데 자리를 정하지 않았습니다";
        if (!layout.contains(entrance) || !layout.contains(center)) return "들어오는 자리나 가운데 자리가 구역 밖에 있습니다";
        for (Map.Entry<String, List<Point>> group : spots.entrySet()) {
            if (!group.getValue().stream().allMatch(layout::contains)) return "구역 밖에 있는 자리가 있습니다: " + group.getKey();
        }
        return null;
    }

    /** 맵에서 이 방을 쓸 수 없는 이유. 쓸 수 있으면 null. 청크를 읽으므로 방을 열 때와 확인할 때만 부른다. */
    public String findMapProblem() {
        if (layout.generated()) return null;
        World world = Bukkit.getWorld(layout.world());
        if (world == null) return "없는 월드입니다: " + layout.world();
        if (!isStandable(world, entrance)) return "들어오는 자리에 설 수 없습니다. 맵이 다르거나 막혀 있습니다 (" + layout.world() + " " + entrance.describe() + ")";
        if (!isStandable(world, center)) return "가운데 자리에 설 수 없습니다. 맵이 다르거나 막혀 있습니다 (" + layout.world() + " " + center.describe() + ")";
        return null;
    }

    private static boolean isStandable(World world, Point point) {
        Block feet = world.getBlockAt((int) Math.floor(point.x()), (int) Math.floor(point.y()), (int) Math.floor(point.z()));
        if (!feet.getRelative(0, 1, 0).isPassable()) return false;
        if (!feet.isPassable()) return !feet.getType().isOccluding(); // 반 블록 위에 서 있을 수 있다
        return !feet.getRelative(0, -1, 0).isPassable() || !feet.getRelative(0, -2, 0).isPassable();
    }
}
