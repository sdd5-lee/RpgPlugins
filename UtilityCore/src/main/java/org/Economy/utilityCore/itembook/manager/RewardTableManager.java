package org.Economy.utilityCore.itembook.manager;

import org.Economy.utilityCore.Base64Util;
import org.Economy.utilityCore.UtilityCore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class RewardTableManager {
    private final UtilityCore plugin;
    private File file;
    private FileConfiguration config;

    public RewardTableManager(UtilityCore plugin) {
        this.plugin = plugin;
        loadTables();
    }

    private void loadTables() {
        file = new File(plugin.getDataFolder(), "rewardtables.yml");
        if (!file.exists()) {
            try { file.createNewFile(); } catch (IOException ignored) {}
        }
        config = YamlConfiguration.loadConfiguration(file);
    }

    public void saveTable(String tableName, ItemStack[] contents) {
        if (!config.contains("tables." + tableName)) return; // 고치는 사이에 지워졌다
        List<String> b64List = new ArrayList<>();
        for (ItemStack item : contents) {
            if (item != null && item.getType() != Material.AIR) {
                b64List.add(Base64Util.itemStackToBase64(item));
            }
        }
        config.set("tables." + tableName, b64List);
        try { config.save(file); } catch (IOException ignored) {}
    }

    public boolean createTable(String tableName) {
        if (config.contains("tables." + tableName)) return false;
        config.set("tables." + tableName, new ArrayList<String>());
        try { config.save(file); } catch (IOException ignored) {}
        return true;
    }

    public boolean deleteTable(String tableName) {
        if (!config.contains("tables." + tableName)) return false;
        config.set("tables." + tableName, null);
        try { config.save(file); } catch (IOException ignored) {}
        return true;
    }

    public List<String> getTableList() {
        if (!config.contains("tables")) return new ArrayList<>();
        return new ArrayList<>(config.getConfigurationSection("tables").getKeys(false));
    }

    public int countItems(String tableName) {
        return config.getStringList("tables." + tableName).size();
    }

    public void openEditGUI(Player player, String tableName) {
        Inventory inv = Bukkit.createInventory(null, 54, "§0[보상테이블 수정] " + tableName);
        List<String> b64List = config.getStringList("tables." + tableName);
        for (int i = 0; i < Math.min(b64List.size(), 54); i++) {
            inv.setItem(i, Base64Util.itemStackFromBase64(b64List.get(i)));
        }
        player.openInventory(inv);
    }

    public void giveAllItems(Player player, String tableName) {
        List<String> b64List = config.getStringList("tables." + tableName);
        for (String b64 : b64List) {
            ItemStack item = Base64Util.itemStackFromBase64(b64);
            if (item != null) {
                for (ItemStack left : player.getInventory().addItem(item).values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), left);
                }
            }
        }
    }
}