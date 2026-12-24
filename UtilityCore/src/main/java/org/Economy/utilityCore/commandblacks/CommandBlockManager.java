package org.Economy.utilityCore.commandblacks;

import org.Economy.utilityCore.UtilityCore;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CommandBlockManager {

    private final UtilityCore plugin;
    private File file;
    private FileConfiguration config;

    // "world;x;y;z" -> 실행할 명령어 목록 (콘솔 권한으로 실행, {player}/{world} 치환)
    private final Map<String, List<String>> blockCommandsMap = new HashMap<>();

    public CommandBlockManager(UtilityCore plugin) {
        this.plugin = plugin;
        load();
    }

    private String keyOf(Location loc) {
        return loc.getWorld().getName() + ";" + loc.getBlockX() + ";" + loc.getBlockY() + ";" + loc.getBlockZ();
    }

    public void load() {
        blockCommandsMap.clear();
        file = new File(plugin.getDataFolder(), "command_blocks.yml");
        if (!file.exists()) {
            try { file.createNewFile(); } catch (IOException e) { e.printStackTrace(); }
        }
        config = YamlConfiguration.loadConfiguration(file);

        if (config.contains("blocks")) {
            for (String key : config.getConfigurationSection("blocks").getKeys(false)) {
                List<String> commands = config.getStringList("blocks." + key + ".commands");
                blockCommandsMap.put(key, new ArrayList<>(commands));
            }
        }
    }

    private void save() {
        try {
            config.save(file);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /** 블록에 명령어 목록을 새로 등록합니다 (기존 것은 덮어씀). */
    public void registerBlock(Block block, List<String> commands) {
        String key = keyOf(block.getLocation());
        blockCommandsMap.put(key, new ArrayList<>(commands));
        config.set("blocks." + key + ".commands", commands);
        save();
    }

    /** 이미 등록된 블록에 명령어를 하나 추가합니다. 등록되어 있지 않다면 새로 만듭니다. */
    public void addCommand(Block block, String command) {
        String key = keyOf(block.getLocation());
        List<String> commands = blockCommandsMap.computeIfAbsent(key, k -> new ArrayList<>());
        commands.add(command);
        config.set("blocks." + key + ".commands", commands);
        save();
    }

    public boolean unregisterBlock(Block block) {
        String key = keyOf(block.getLocation());
        if (blockCommandsMap.remove(key) == null) return false;
        config.set("blocks." + key, null);
        save();
        return true;
    }

    public boolean isRegistered(Block block) {
        return blockCommandsMap.containsKey(keyOf(block.getLocation()));
    }

    public List<String> getCommands(Block block) {
        return blockCommandsMap.get(keyOf(block.getLocation()));
    }
}