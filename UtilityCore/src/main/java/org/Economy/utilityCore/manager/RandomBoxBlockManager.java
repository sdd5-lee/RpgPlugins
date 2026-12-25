package org.Economy.utilityCore.manager;

import org.Economy.utilityCore.UtilityCore;
import org.Economy.utilityCore.YamlFiles;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

public class RandomBoxBlockManager {

    private final UtilityCore plugin;
    private File file;
    private FileConfiguration config;

    public static class BlockData {
        public String boxName;
        public long cost;

        public BlockData(String boxName, long cost) {
            this.boxName = boxName;
            this.cost = cost;
        }
    }

    // "world;x;y;z" -> {상자이름, 비용}
    private final Map<String, BlockData> blockDataMap = new HashMap<>();

    public RandomBoxBlockManager(UtilityCore plugin) {
        this.plugin = plugin;
        load();
    }

    private String keyOf(Location loc) {
        return loc.getWorld().getName() + ";" + loc.getBlockX() + ";" + loc.getBlockY() + ";" + loc.getBlockZ();
    }

    public void load() {
        blockDataMap.clear();
        file = new File(plugin.getDataFolder(), "randombox_blocks.yml");
        config = YamlFiles.read(plugin, file);

        if (config.contains("blocks")) {
            for (String key : config.getConfigurationSection("blocks").getKeys(false)) {
                String boxName = config.getString("blocks." + key + ".boxName");
                long cost = config.getLong("blocks." + key + ".cost", 0L);
                blockDataMap.put(key, new BlockData(boxName, cost));
            }
        }
    }

    private void save() {
        YamlFiles.write(plugin, config, file);
    }

    public boolean registerBlock(Block block, String boxName, long cost) {
        String key = keyOf(block.getLocation());
        if (blockDataMap.containsKey(key)) return false;
        blockDataMap.put(key, new BlockData(boxName, cost));
        config.set("blocks." + key + ".boxName", boxName);
        config.set("blocks." + key + ".cost", cost);
        save();
        return true;
    }

    public boolean unregisterBlock(Block block) {
        String key = keyOf(block.getLocation());
        if (blockDataMap.remove(key) == null) return false;
        config.set("blocks." + key, null);
        save();
        return true;
    }

    public BlockData getBlockData(Block block) {
        return blockDataMap.get(keyOf(block.getLocation()));
    }
}