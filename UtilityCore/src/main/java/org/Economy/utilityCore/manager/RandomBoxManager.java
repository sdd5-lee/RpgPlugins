package org.Economy.utilityCore.manager;

import org.Economy.utilityCore.UtilityCore;
import org.Economy.utilityCore.Base64Util;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class RandomBoxManager {

    private final UtilityCore plugin;
    private File file;
    private FileConfiguration config;
    private final NamespacedKey boxKey;

    private final Map<String, List<ItemStack>> boxContents = new HashMap<>();

    public RandomBoxManager(UtilityCore plugin) {
        this.plugin = plugin;
        this.boxKey = new NamespacedKey(plugin, "random_box_id");
        loadBoxes();
    }

    public void loadBoxes() {
        boxContents.clear();
        file = new File(plugin.getDataFolder(), "randombox.yml");
        if (!file.exists()) {
            try { file.createNewFile(); } catch (IOException e) { e.printStackTrace(); }
        }
        config = YamlConfiguration.loadConfiguration(file);

        if (config.contains("boxes")) {
            for (String boxName : config.getConfigurationSection("boxes").getKeys(false)) {
                List<String> base64List = config.getStringList("boxes." + boxName);
                List<ItemStack> items = new ArrayList<>();
                for (String b64 : base64List) {
                    ItemStack item = Base64Util.itemStackFromBase64(b64);
                    if (item != null) items.add(item);
                }
                boxContents.put(boxName, items);
            }
        }
    }

    /** @return 그사이 지워진 상자라서 저장하지 않았으면 false */
    public boolean saveBox(String boxName, ItemStack[] contents) {
        if (!exists(boxName)) return false;
        List<String> base64List = new ArrayList<>();
        List<ItemStack> items = new ArrayList<>();

        for (ItemStack item : contents) {
            if (item != null && item.getType() != Material.AIR) {
                base64List.add(Base64Util.itemStackToBase64(item));
                items.add(item);
            }
        }

        boxContents.put(boxName, items);
        config.set("boxes." + boxName, base64List);

        save();
        return true;
    }

    private void save() {
        try { config.save(file); } catch (IOException e) { e.printStackTrace(); }
    }

    public boolean createBox(String boxName) {
        if (boxContents.containsKey(boxName)) return false;
        boxContents.put(boxName, new ArrayList<>());
        config.set("boxes." + boxName, new ArrayList<>());
        save();
        return true;
    }

    /** 이미 나눠 준 상자와 등록한 블록은 비어 있는 상자로 남아 열리지 않는다. */
    public boolean deleteBox(String boxName) {
        if (boxContents.remove(boxName) == null) return false;
        config.set("boxes." + boxName, null);
        save();
        return true;
    }

    public boolean exists(String boxName) {
        return boxContents.containsKey(boxName);
    }

    public Set<String> getBoxNames() {
        return boxContents.keySet();
    }

    public List<ItemStack> getContents(String boxName) {
        return boxContents.getOrDefault(boxName, new ArrayList<>());
    }

    public void openEditGUI(org.bukkit.entity.Player player, String boxName) {
        Inventory inv = Bukkit.createInventory(null, 54, "§0[랜덤상자 수정] " + boxName);
        List<ItemStack> items = getContents(boxName);
        for (int i = 0; i < Math.min(items.size(), 54); i++) {
            inv.setItem(i, items.get(i).clone());
        }
        player.openInventory(inv);
    }

    public ItemStack createBoxItem(String boxName, int amount) {
        ItemStack box = new ItemStack(Material.CHEST, amount);
        ItemMeta meta = box.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6§l[랜덤상자] §f" + boxName);
            meta.setLore(Arrays.asList(
                    "§8§m------------------------",
                    "§7바닥에 대고 §e우클릭§7하시면 상자가 열리며",
                    "§7내용물 중 §b랜덤으로 1개의 아이템§7을 획득합니다.",
                    "§8§m------------------------"
            ));
            meta.getPersistentDataContainer().set(boxKey, PersistentDataType.STRING, boxName);
            box.setItemMeta(meta);
        }
        return box;
    }

    public NamespacedKey getBoxKey() {
        return boxKey;
    }
}