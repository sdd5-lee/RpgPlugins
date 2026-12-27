package org.rpg.rpgTrigger.content;

import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.Map;

/** 블록 하나의 자리. */
public record BlockSpot(String world, int x, int y, int z) {

    public static BlockSpot of(Block block) {
        return new BlockSpot(block.getWorld().getName(), block.getX(), block.getY(), block.getZ());
    }

    static BlockSpot read(ConfigurationSection section) {
        if (section.getString("world", "").isEmpty() || !section.isInt("x") || !section.isInt("y") || !section.isInt("z")) {
            throw new IllegalArgumentException("블록은 {world: 월드, x: 0, y: 0, z: 0}으로 적습니다");
        }
        return new BlockSpot(section.getString("world"), section.getInt("x"), section.getInt("y"), section.getInt("z"));
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("world", world);
        map.put("x", x);
        map.put("y", y);
        map.put("z", z);
        return map;
    }

    @Override
    public String toString() {
        return world + " " + x + ", " + y + ", " + z;
    }
}
