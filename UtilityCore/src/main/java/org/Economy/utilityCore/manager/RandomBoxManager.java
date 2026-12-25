package org.Economy.utilityCore.manager;

import org.Economy.utilityCore.Base64Util;
import org.Economy.utilityCore.UtilityCore;
import org.Economy.utilityCore.YamlFiles;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public class RandomBoxManager {

    public static final int DEFAULT_WEIGHT = 10;
    public static final int MAX_WEIGHT = 1_000_000;
    private static final int GUI_SIZE = 54;
    /** /인챈트로 만든 책의 표시. */
    private static final Set<NamespacedKey> ENCHANT_BOOKS =
            Set.of(new NamespacedKey("utilitycore", "book_enchant_name"), new NamespacedKey("utilitycore", "multi_enchant_data"));

    /** 상자에 든 아이템. 상자 안의 가중치를 모두 더한 것에서 차지하는 만큼 나온다. */
    public record BoxItem(ItemStack item, int weight) {

        /** 이름표가 없으면 아이템 종류. */
        public String name() {
            return item.hasItemMeta() && item.getItemMeta().hasDisplayName() ? item.getItemMeta().getDisplayName() : "§b" + item.getType().name();
        }
    }

    private final UtilityCore plugin;
    private final File file;
    private final FileConfiguration config;
    private final NamespacedKey boxKey;
    private final Map<String, List<BoxItem>> boxes = new HashMap<>();

    public RandomBoxManager(UtilityCore plugin) {
        this.plugin = plugin;
        this.boxKey = new NamespacedKey(plugin, "random_box_id");
        this.file = new File(plugin.getDataFolder(), "randombox.yml");
        this.config = YamlFiles.read(plugin, file);
        ConfigurationSection section = config.getConfigurationSection("boxes");
        if (section == null) return;
        for (String boxName : section.getKeys(false)) boxes.put(boxName, read(boxName, section.getList(boxName, List.of())));
    }

    private List<BoxItem> read(String boxName, List<?> raw) {
        List<BoxItem> items = new ArrayList<>();
        int unreadable = 0;
        for (Object entry : raw) {
            BoxItem item = read(entry);
            if (item == null) unreadable++;
            else items.add(item);
        }
        if (unreadable > 0) {
            plugin.getLogger().warning("랜덤상자 " + boxName + "에 읽을 수 없는 아이템이 " + unreadable + "개 있습니다. 상자를 고치면 사라집니다.");
        }
        if (items.stream().anyMatch(item -> !isAllowed(item.item()))) {
            plugin.getLogger().warning("랜덤상자 " + boxName + "에 장비나 성장 재료가 들어 있습니다. 소모품과 꾸미기 아이템만 넣어 주세요.");
        }
        return items;
    }

    /** 가중치가 없던 때의 파일에는 아이템만 글자로 적혀 있다. */
    private static BoxItem read(Object entry) {
        if (!(entry instanceof Map<?, ?> map)) return read(entry, DEFAULT_WEIGHT);
        return read(map.get("item"), map.get("weight") instanceof Number weight ? Math.clamp(weight.longValue(), 1, MAX_WEIGHT) : DEFAULT_WEIGHT);
    }

    private static BoxItem read(Object base64, int weight) {
        ItemStack item = base64 instanceof String text ? Base64Util.itemStackFromBase64(text) : null;
        return item == null ? null : new BoxItem(item, weight);
    }

    private void save(String boxName, List<BoxItem> items) {
        boxes.put(boxName, items);
        config.set("boxes." + boxName, items.stream()
                .map(RandomBoxManager::write).toList());
        YamlFiles.write(plugin, config, file);
    }

    private static Map<String, Object> write(BoxItem item) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("item", Base64Util.itemStackToBase64(item.item()));
        entry.put("weight", item.weight());
        return entry;
    }

    /** 장비와 성장 재료는 싸워서 얻는다. 랜덤상자에는 소모품과 꾸미기 아이템만 넣는다. */
    public static boolean isAllowed(ItemStack item) {
        if (item.getType().getMaxDurability() > 0) return false; // 무기, 갑옷, 도구
        if (!item.hasItemMeta()) return true;
        ItemMeta meta = item.getItemMeta();
        if (meta instanceof EnchantmentStorageMeta book && book.hasStoredEnchants()) return false;
        return meta.getPersistentDataContainer().getKeys().stream()
                .noneMatch(key -> key.getNamespace().equals("rpgitem") || ENCHANT_BOOKS.contains(key));
    }

    /**
     * 구성품을 바꾼다. 전부터 있던 아이템의 가중치는 그대로 둔다.
     *
     * @return 그사이 지워진 상자라서 저장하지 않았으면 false
     */
    public boolean setItems(String boxName, List<ItemStack> contents) {
        if (!exists(boxName)) return false;
        List<BoxItem> before = new ArrayList<>(getItems(boxName));
        save(boxName, contents.stream().map(item -> new BoxItem(item.clone(), takeWeight(before, item))).toList());
        return true;
    }

    /** 같은 아이템이 여러 칸에 있으면 앞에서부터 하나씩 맞춘다. */
    private static int takeWeight(List<BoxItem> before, ItemStack item) {
        for (BoxItem old : before) {
            if (!old.item().isSimilar(item)) continue;
            before.remove(old);
            return old.weight();
        }
        return DEFAULT_WEIGHT;
    }

    /**
     * @param index    {@link #getItems}의 순서. 0부터
     * @param expected 바꾸려는 아이템. 그사이 구성품이 바뀌었으면 바꾸지 않고 false
     */
    public boolean setWeight(String boxName, int index, BoxItem expected, int weight) {
        List<BoxItem> items = new ArrayList<>(getItems(boxName));
        if (index >= items.size() || !items.get(index).equals(expected)) return false;
        items.set(index, new BoxItem(expected.item(), Math.clamp(weight, 1, MAX_WEIGHT)));
        save(boxName, List.copyOf(items));
        return true;
    }

    public boolean createBox(String boxName) {
        if (exists(boxName)) return false;
        save(boxName, List.of());
        return true;
    }

    /** 이미 나눠 준 상자와 등록한 블록은 비어 있는 상자로 남아 열리지 않는다. */
    public boolean deleteBox(String boxName) {
        if (boxes.remove(boxName) == null) return false;
        config.set("boxes." + boxName, null);
        YamlFiles.write(plugin, config, file);
        return true;
    }

    public boolean exists(String boxName) {
        return boxes.containsKey(boxName);
    }

    public Set<String> getBoxNames() {
        return boxes.keySet();
    }

    /** 없는 상자면 빈 목록. */
    public List<BoxItem> getItems(String boxName) {
        return boxes.getOrDefault(boxName, List.of());
    }

    /** 나올 확률. 예: "12.50%" */
    public String getChance(String boxName, BoxItem item) {
        return String.format(Locale.ROOT, "%.2f%%", item.weight() * 100.0 / totalWeight(getItems(boxName)));
    }

    /** @throws IllegalArgumentException 쓸 수 없는 숫자면 */
    public static int parseWeight(String text) {
        int weight;
        try {
            weight = Integer.parseInt(text.replace(",", ""));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("가중치는 정수로 적어 주세요: " + text);
        }
        if (weight < 1 || weight > MAX_WEIGHT) throw new IllegalArgumentException("가중치에는 1부터 " + MAX_WEIGHT + "까지 쓸 수 있습니다.");
        return weight;
    }

    private static long totalWeight(List<BoxItem> items) {
        return items.stream().mapToLong(BoxItem::weight).sum();
    }

    /** 확률대로 하나를 뽑는다. 비어 있는 상자면 null. */
    public ItemStack draw(String boxName) {
        List<BoxItem> items = getItems(boxName);
        if (items.isEmpty()) return null;
        long left = ThreadLocalRandom.current().nextLong(totalWeight(items));
        for (BoxItem item : items) {
            left -= item.weight();
            if (left < 0) return item.item().clone();
        }
        throw new IllegalStateException("가중치의 합이 맞지 않습니다: " + boxName);
    }

    public void openEditGUI(Player player, String boxName) {
        Inventory inv = Bukkit.createInventory(null, GUI_SIZE, "§0[랜덤상자 수정] " + boxName);
        List<BoxItem> items = getItems(boxName);
        for (int i = 0; i < Math.min(items.size(), GUI_SIZE); i++) inv.setItem(i, items.get(i).item().clone());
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
