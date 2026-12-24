package org.Economy.utilityCore.itembook.manager;

import org.Economy.utilityCore.Base64Util;
import org.Economy.utilityCore.UtilityCore;
import org.farmPlugin.bankSystem.BankSystem;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class ItemBookManager {
    private final UtilityCore plugin;
    private final RewardTableManager tableManager;
    private FileConfiguration data;
    private File file;

    private final NamespacedKey bookItemKey;

    public static final int[] CONTENT_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
    };
    public static final int PAGE_SIZE = CONTENT_SLOTS.length;

    public ItemBookManager(UtilityCore plugin, RewardTableManager tableManager) {
        this.plugin = plugin;
        this.tableManager = tableManager;
        this.bookItemKey = new NamespacedKey(plugin, "itembook_name");
        load();
    }

    public NamespacedKey getBookItemKey() { return bookItemKey; }

    public ItemStack createBookItem(String book) {
        ItemStack item = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§d" + book + "도감");
        meta.setLore(List.of("§7우클릭하여 도감을 엽니다."));
        meta.getPersistentDataContainer().set(bookItemKey, PersistentDataType.STRING, book);
        item.setItemMeta(meta);
        return item;
    }

    private void load() {
        file = new File(plugin.getDataFolder(), "itembooks.yml");
        if (!file.exists()) {
            try {
                if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
                file.createNewFile();
            } catch (IOException e) { e.printStackTrace(); }
        }
        data = YamlConfiguration.loadConfiguration(file);
    }

    public void save() { try { data.save(file); } catch (IOException ignored) {} }

    public List<String> getBookList() {
        return data.contains("books") ? new ArrayList<>(data.getConfigurationSection("books").getKeys(false)) : new ArrayList<>();
    }

    public boolean createBook(String book) {
        if (data.contains("books." + book)) return false;
        data.createSection("books." + book + ".items");
        data.createSection("books." + book + ".milestones");
        data.set("books." + book + ".nextId", 0);
        save();
        return true;
    }

    public boolean deleteBook(String book) {
        if (!data.contains("books." + book)) return false;
        data.set("books." + book, null);
        save();
        return true;
    }

    public boolean resetBookProgress(String book) {
        if (!data.contains("books." + book)) return false;
        if (data.contains("players")) {
            for (String uuid : data.getConfigurationSection("players").getKeys(false)) {
                data.set("players." + uuid + "." + book, null);
            }
            save();
        }
        return true;
    }

    public String allocateItemId(String book) {
        int next = data.getInt("books." + book + ".nextId", 0);
        data.set("books." + book + ".nextId", next + 1);
        save();
        return String.valueOf(next);
    }

    public List<String> getItemIds(String book) {
        ConfigurationSection sec = data.getConfigurationSection("books." + book + ".items");
        if (sec == null) return new ArrayList<>();
        List<String> ids = new ArrayList<>(sec.getKeys(false));
        ids.sort(Comparator.comparingInt(Integer::parseInt));
        return ids;
    }

    public int getTotalPages(String book) {
        int total = getItemIds(book).size();
        return Math.max(1, (int) Math.ceil(total / (double) PAGE_SIZE));
    }

    /**
     * 관리자 "아이템설정" 화면 전용 페이지 수.
     * getTotalPages()는 등록된 아이템 수만 보고 계산해서, 페이지가 꽉 찬 상태(예: 21개)면
     * 새 아이템을 추가할 빈 칸이 있는 다음 페이지로 갈 방법이 없어짐 - 그래서 +1개 여유를 둠.
     */
    public int getAdminTotalPages(String book) {
        int total = getItemIds(book).size();
        return Math.max(1, (int) Math.ceil((total + 1) / (double) PAGE_SIZE));
    }

    public String getItemIdForSlot(String book, int page, int slot) {
        int offset = -1;
        for (int i = 0; i < CONTENT_SLOTS.length; i++) {
            if (CONTENT_SLOTS[i] == slot) { offset = i; break; }
        }
        if (offset == -1) return null;
        List<String> ids = getItemIds(book);
        int index = (page - 1) * PAGE_SIZE + offset;
        if (index < 0 || index >= ids.size()) return null;
        return ids.get(index);
    }

    public ItemStack getFrameItem() {
        ItemStack frame = data.contains("settings.frame") ? data.getItemStack("settings.frame") : new ItemStack(Material.BOOK);
        ItemStack cleaned = frame.clone();
        ItemMeta meta = cleaned.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(" ");
            try { meta.setHideTooltip(true); } catch (Throwable ignored) {}
            cleaned.setItemMeta(meta);
        }
        return cleaned;
    }

    public void setFrameItem(ItemStack item) {
        data.set("settings.frame", item);
        save();
    }

    public Inventory createUserGUI(Player player, String book, int page) {
        int totalPages = getTotalPages(book);
        page = Math.max(1, Math.min(page, totalPages));

        Inventory inv = Bukkit.createInventory(null, 54, "§0" + book + " 도감 - " + page + "페이지");
        ItemStack frame = getFrameItem();

        for(int i=0; i<9; i++) inv.setItem(i, frame);
        setupProgressBar(inv, book, player);

        for (int i = 9; i <= 35; i++) {
            if (i % 9 == 0 || i % 9 == 8) inv.setItem(i, frame);
        }

        for (int i = 36; i <= 44; i++) inv.setItem(i, pane(Material.WHITE_STAINED_GLASS_PANE, " "));

        if (page > 1) inv.setItem(45, pane(Material.RED_STAINED_GLASS_PANE, "§c◀ 이전 페이지"));
        if (page < totalPages) inv.setItem(53, pane(Material.BLUE_STAINED_GLASS_PANE, "§c다음 페이지 ▶"));

        List<String> ids = getItemIds(book);
        int startIdx = (page - 1) * PAGE_SIZE;
        for (int offset = 0; offset < CONTENT_SLOTS.length; offset++) {
            int itemIndex = startIdx + offset;
            int slot = CONTENT_SLOTS[offset];
            if (itemIndex >= ids.size()) {
                inv.setItem(slot, pane(Material.GRAY_STAINED_GLASS_PANE, " "));
                continue;
            }
            String id = ids.get(itemIndex);
            String path = "books." + book + ".items." + id;
            ItemStack original = Base64Util.itemStackFromBase64(data.getString(path + ".b64"));
            String name = data.getString(path + ".name");

            long money = data.getLong(path + ".money", 0L);
            String table = data.getString(path + ".table", "없음");

            boolean registered = hasRegistered(player.getUniqueId(), book, id);
            inv.setItem(slot, renderUserItem(original, name, registered, money, table));
        }

        return inv;
    }

    private ItemStack renderUserItem(ItemStack original, String name, boolean registered, long money, String table) {
        ItemStack item = original.clone();
        int reqAmount = original.getAmount();

        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§f" + name);

        List<String> lore = meta.hasLore() ? meta.getLore() : new ArrayList<>();
        lore.add("");

        lore.add("§7[ 필요 수량: §e" + reqAmount + "개 §7]");

        if (money > 0 || !table.equals("없음")) {
            lore.add("");
            lore.add("§6[ 등록 보상 ]");
            if (money > 0) lore.add("§f- 지급 재화: §e" + money + "원");
            if (!table.equals("없음")) lore.add("§f- 지급 상자: §b" + table);
        }

        lore.add("");
        if (!registered) {
            lore.add("§c[ 미등록 - 클릭하여 등록 ]");
        } else {
            lore.add("§a[ 등록 완료 ]");
        }
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private void setupProgressBar(Inventory inv, String book, Player player) {
        int total = getTotalItems(book);
        int reg = getRegCount(player.getUniqueId(), book);
        double pct = total == 0 ? 0 : ((double) reg / total) * 100.0;

        inv.setItem(0, progressPane(pct >= 12.5 ? Material.LIME_STAINED_GLASS_PANE : Material.WHITE_STAINED_GLASS_PANE, pct, reg, total));
        inv.setItem(1, progressPane(pct >= 25.0 ? Material.LIME_STAINED_GLASS_PANE : Material.WHITE_STAINED_GLASS_PANE, pct, reg, total));
        inv.setItem(2, progressPane(pct >= 37.5 ? Material.LIME_STAINED_GLASS_PANE : Material.WHITE_STAINED_GLASS_PANE, pct, reg, total));
        inv.setItem(3, progressPane(pct >= 50.0 ? Material.LIME_STAINED_GLASS_PANE : Material.WHITE_STAINED_GLASS_PANE, pct, reg, total));
        inv.setItem(5, progressPane(pct >= 75.0 ? Material.LIME_STAINED_GLASS_PANE : Material.WHITE_STAINED_GLASS_PANE, pct, reg, total));
        inv.setItem(7, progressPane(pct >= 100.0 ? Material.LIME_STAINED_GLASS_PANE : Material.WHITE_STAINED_GLASS_PANE, pct, reg, total));

        setupMilestoneSlot(inv, 4, 50, pct, book, player);
        setupMilestoneSlot(inv, 6, 75, pct, book, player);
        setupMilestoneSlot(inv, 8, 100, pct, book, player);
    }

    private ItemStack progressPane(Material mat, double curPct, int reg, int total) {
        ItemStack i = new ItemStack(mat);
        ItemMeta m = i.getItemMeta();
        if (m != null) {
            m.setDisplayName("§a📊 도감 진행도: §f" + String.format("%.1f", curPct) + "%");
            m.setLore(List.of("§7수집한 아이템: §e" + reg + " §7/ " + total));
            i.setItemMeta(m);
        }
        return i;
    }

    private void setupMilestoneSlot(Inventory inv, int slot, int req, double curPct, String book, Player p) {
        String path = "books." + book + ".milestones." + req;
        long money = data.getLong(path + ".money", 0L);
        String table = data.getString(path + ".table", "없음");

        if (money == 0 && table.equals("없음")) {
            inv.setItem(slot, pane(curPct >= req ? Material.LIME_STAINED_GLASS_PANE : Material.WHITE_STAINED_GLASS_PANE, " "));
            return;
        }

        List<String> lore = new ArrayList<>();
        lore.add("§7[ 달성 보상 내역 ]");
        if (money > 0) lore.add("§f- 지급 재화: §e" + money + "원");
        if (!table.equals("없음")) lore.add("§f- 지급 상자: §b" + table);
        lore.add("");

        if (data.getBoolean("players." + p.getUniqueId() + "." + book + ".milestones." + req, false)) {
            lore.add("§9[ 이미 수령한 보상입니다 ]");
            inv.setItem(slot, buildRewardItem(Material.BARREL, "§9" + req + "% 달성 보상", lore));
        } else if (curPct >= req) {
            lore.add("§a[ 클릭하여 보상 수령하기 ]");
            inv.setItem(slot, buildRewardItem(Material.CHEST, "§a" + req + "% 달성 보상", lore));
        } else {
            lore.add("§c[ 달성도가 부족합니다 ]");
            inv.setItem(slot, buildRewardItem(Material.ENDER_CHEST, "§c" + req + "% 달성 보상", lore));
        }
    }

    private ItemStack buildRewardItem(Material mat, String name, List<String> lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean tryRegisterItem(Player p, String book, String itemId) {
        String path = "books." + book + ".items." + itemId;
        if (!data.contains(path)) return false;

        ItemStack reqItem = Base64Util.itemStackFromBase64(data.getString(path + ".b64"));
        int requiredAmount = reqItem.getAmount();

        Inventory inv = p.getInventory();
        int totalOwned = 0;
        for (ItemStack item : inv.getContents()) {
            if (item != null && item.isSimilar(reqItem)) {
                totalOwned += item.getAmount();
            }
        }

        if (totalOwned < requiredAmount) return false;

        int leftToRemove = requiredAmount;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item != null && item.isSimilar(reqItem)) {
                if (item.getAmount() <= leftToRemove) {
                    leftToRemove -= item.getAmount();
                    inv.setItem(i, null);
                } else {
                    item.setAmount(item.getAmount() - leftToRemove);
                    leftToRemove = 0;
                }
                if (leftToRemove <= 0) break;
            }
        }

        data.set("players." + p.getUniqueId() + "." + book + ".registered." + itemId, true);
        save();

        long money = data.getLong(path + ".money", 0L);
        if (money > 0) BankSystem.getInstance().getBankManager().addMoney(p.getUniqueId(), money);

        String table = data.getString(path + ".table");
        if (table != null && !table.equals("없음")) tableManager.giveAllItems(p, table);

        return true;
    }

    public void claimMilestone(Player p, String book, int req) {
        String path = "books." + book + ".milestones." + req;
        long money = data.getLong(path + ".money", 0L);
        if (money > 0) BankSystem.getInstance().getBankManager().addMoney(p.getUniqueId(), money);

        String table = data.getString(path + ".table");
        if (table != null && !table.equals("없음")) tableManager.giveAllItems(p, table);

        data.set("players." + p.getUniqueId() + "." + book + ".milestones." + req, true);
        save();
    }

    // 💡 추가된 전체 지급 메서드
    public void giveAllRequiredItems(Player p, String book) {
        if (!data.contains("books." + book)) return;
        List<String> ids = getItemIds(book);
        int count = 0;

        for (String id : ids) {
            String b64 = data.getString("books." + book + ".items." + id + ".b64");
            if (b64 != null) {
                ItemStack item = Base64Util.itemStackFromBase64(b64);
                if (item != null) {
                    // 아이템을 지급하고 인벤토리가 꽉 차서 남은 아이템은 바닥에 드롭
                    HashMap<Integer, ItemStack> leftover = p.getInventory().addItem(item.clone());
                    for (ItemStack left : leftover.values()) {
                        p.getWorld().dropItem(p.getLocation(), left);
                    }
                    count++;
                }
            }
        }
        p.sendMessage("§a[" + book + "] 도감에 필요한 아이템 " + count + "종을 지급했습니다. (인벤토리 부족 시 바닥에 드롭됨)");
    }

    public int getTotalItems(String book) {
        ConfigurationSection sec = data.getConfigurationSection("books." + book + ".items");
        return sec == null ? 0 : sec.getKeys(false).size();
    }
    public int getRegCount(UUID uuid, String book) {
        ConfigurationSection sec = data.getConfigurationSection("players." + uuid + "." + book + ".registered");
        return sec == null ? 0 : sec.getKeys(false).size();
    }
    public boolean hasRegistered(UUID uuid, String book, String itemId) {
        return data.getBoolean("players." + uuid + "." + book + ".registered." + itemId, false);
    }
    public boolean hasClaimed(UUID uuid, String book, int req) {
        return data.getBoolean("players." + uuid + "." + book + ".milestones." + req, false);
    }

    public ItemStack pane(Material mat, String name) {
        ItemStack i = new ItemStack(mat);
        ItemMeta m = i.getItemMeta();
        if (m != null) {
            m.setDisplayName(name);
            if (name.equals(" ")) {
                try { m.setHideTooltip(true); } catch (Throwable ignored) {}
            }
            i.setItemMeta(m);
        }
        return i;
    }

    public FileConfiguration getData() { return data; }
}