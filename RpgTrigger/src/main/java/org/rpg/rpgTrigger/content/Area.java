package org.rpg.rpgTrigger.content;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 월드 안의 상자. 양쪽 끝의 블록까지 들어간다. */
public record Area(String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    private static final int DIMENSIONS = 3;

    static Area read(ConfigurationSection section) {
        List<Integer> from = section.getIntegerList("from");
        List<Integer> to = section.getIntegerList("to");
        String world = section.getString("world", "");
        if (world.isEmpty() || from.size() != DIMENSIONS || to.size() != DIMENSIONS) {
            throw new IllegalArgumentException("구역은 {world: 월드, from: [x, y, z], to: [x, y, z]}로 적습니다");
        }
        return between(world, from, to);
    }

    private static Area between(String world, List<Integer> from, List<Integer> to) {
        return new Area(world, Math.min(from.get(0), to.get(0)), Math.min(from.get(1), to.get(1)), Math.min(from.get(2), to.get(2)),
                Math.max(from.get(0), to.get(0)), Math.max(from.get(1), to.get(1)), Math.max(from.get(2), to.get(2)));
    }

    /**
     * 완드로 고른 두 블록을 모서리로 하는 구역.
     *
     * @param headroom 바닥을 골라도 그 위에 선 유저가 들어가도록 위로 더하는 칸 수
     */
    public static Area of(Location one, Location other, int headroom) {
        if (!one.getWorld().equals(other.getWorld())) throw new IllegalArgumentException("두 모서리는 같은 월드에 있어야 합니다.");
        Area area = between(one.getWorld().getName(), List.of(one.getBlockX(), one.getBlockY(), one.getBlockZ()),
                List.of(other.getBlockX(), other.getBlockY(), other.getBlockZ()));
        return new Area(area.world, area.minX, area.minY, area.minZ, area.maxX, area.maxY + headroom, area.maxZ);
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("world", world);
        map.put("from", List.of(minX, minY, minZ));
        map.put("to", List.of(maxX, maxY, maxZ));
        return map;
    }

    public boolean contains(Location at) {
        int x = at.getBlockX();
        int y = at.getBlockY();
        int z = at.getBlockZ();
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ && at.getWorld().getName().equals(world);
    }

    @Override
    public String toString() {
        return world + " (" + minX + ", " + minY + ", " + minZ + ") ~ (" + maxX + ", " + maxY + ", " + maxZ + ")";
    }
}
