package org.Economy.economyShop.shop;

import org.Economy.economyShop.EconomyShopPlugin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Collections;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.logging.Level;

public class ShopManager {

    private final EconomyShopPlugin plugin;
    private File file;
    private FileConfiguration config;

    private final Map<String, Inventory> shopInventories = new HashMap<>();
    private final Map<String, Map<Integer, ShopItemData>> shopDataMap = new HashMap<>(); // key: shopId (title이 아님!)
    private final Map<String, Map<String, Long>> shopPools = new HashMap<>(); // key: shopId -> poolId -> 잔량
    // 💡 [버그 수정] 같은 title을 가진 상점이 여러 개(예: 상점 복사) 있어도 서로 안 꼬이도록,
    // 실제 클릭된 Inventory 객체(참조 동일성 기준)로 shopId를 역으로 찾기 위한 맵
    private final Map<Inventory, String> inventoryToShopId = new java.util.IdentityHashMap<>();
    private final Object saveLock = new Object();

    // 💡 [저장 순서 가드] 비동기 저장 작업들이 스레드풀에서 실행 순서가 뒤바뀌어도,
    // 더 오래된 스냅샷이 더 최신 스냅샷을 덮어쓰지 못하도록 하는 시퀀스 번호
    private final java.util.concurrent.atomic.AtomicLong saveSeq = new java.util.concurrent.atomic.AtomicLong(0);
    private volatile long writtenSeq = 0;

    /** 거래를 모아 저장하는 간격. */
    private static final long TRADE_SAVE_TICKS = 20;
    /** 기다리는 저장. 없으면 null. */
    private BukkitTask tradeSave;

    private NamedItems namedItems = NamedItems.NONE;

    public ShopManager(EconomyShopPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "shop.yml");
        if (!file.exists()) {
            plugin.saveResource("shop.yml", false);
        }
        this.config = readFile();
        loadShops();
    }

    /** 다른 플러그인이 아이템을 모두 등록한 뒤에 부른다. 전에 등록한 상품도 이름표가 있으면 이름으로 구분하게 바꾼다. */
    public void useNamedItems(NamedItems namedItems) {
        this.namedItems = namedItems;
        ConfigurationSection shops = config.getConfigurationSection("shops");
        if (shops == null) return;
        boolean changed = false;
        for (String shopId : shops.getKeys(false)) {
            ConfigurationSection items = shops.getConfigurationSection(shopId + ".items");
            if (items == null) continue;
            for (String slot : items.getKeys(false)) {
                if (items.contains(slot + ".itemId")) continue;
                String id = idOf(Base64Util.itemStackFromBase64(items.getString(slot + ".base64")));
                if (id == null) continue;
                items.set(slot + ".itemId", id);
                changed = true;
            }
        }
        if (changed) saveConfig();
        loadShops();
    }

    // ==========================================
    // 상품의 아이템
    // ==========================================

    private String idOf(ItemStack item) {
        return item == null ? null : namedItems.idOf(item);
    }

    /** 창에 보여 줄 아이템. 이름표가 있으면 지금 설정대로 만든 견본이다. 읽을 수 없는 상품이면 null. */
    public ItemStack getIcon(ShopItemData data) {
        ItemStack sample = data.getItemId() == null ? null : namedItems.sample(data.getItemId());
        return sample != null ? sample : Base64Util.itemStackFromBase64(data.getBase64());
    }

    /** 유저에게 줄 아이템. 만들 수 없으면 빈 목록. */
    public List<ItemStack> createGoods(ShopItemData data, int amount) {
        if (data.getItemId() != null) return namedItems.create(data.getItemId(), amount);
        ItemStack item = Base64Util.itemStackFromBase64(data.getBase64());
        if (item == null) return List.of();
        List<ItemStack> goods = new ArrayList<>();
        for (int left = amount; left > 0; left -= item.getMaxStackSize()) {
            ItemStack stack = item.clone();
            stack.setAmount(Math.min(left, item.getMaxStackSize()));
            goods.add(stack);
        }
        return goods;
    }

    public void give(Player player, List<ItemStack> items) {
        namedItems.give(player, items);
    }

    /** 이 상품으로 사들일 수 있는 아이템인지. */
    public Predicate<ItemStack> matcher(ShopItemData data) {
        if (data.getItemId() != null) return item -> data.getItemId().equals(idOf(item));
        ItemStack wanted = Base64Util.itemStackFromBase64(data.getBase64());
        return item -> item != null && wanted != null && item.isSimilar(wanted);
    }

    /** 하나마다 옵션이 달라서, 유저가 팔 것을 직접 골라야 하는 상품인지. */
    public boolean isEquipment(ShopItemData data) {
        return data.getItemId() != null && namedItems.isEquipment(data.getItemId());
    }

    /** 유저가 팔 수 없게 묶인 장비인지. 직업 무기처럼 공짜로 다시 받을 수 있는 것이다. */
    public boolean isBound(ItemStack item) {
        return namedItems.isBound(item);
    }

    /** 유저가 살 수 없는 이유. 살 수 있으면 null. */
    public String getRefusal(ShopItemData data) {
        return data.getItemId() == null ? null : namedItems.refusal(data.getItemId());
    }

    /** 이 아이템을 상품으로 올렸을 때 유저가 살 수 없는 이유. 살 수 있으면 null. */
    public String getRefusal(ItemStack item) {
        String id = idOf(item);
        return id == null ? null : namedItems.refusal(id);
    }

    /** 유저가 살 수 없는 이유. 살 수 있거나 없는 상품이면 null. */
    public String getRefusal(String shopId, String itemName) {
        Integer slot = findSlotByItemName(shopId, itemName);
        return slot == null ? null : getRefusal(getItemData(shopId, slot));
    }

    private void display(Inventory inv, int slot, ShopItemData data) {
        ItemStack icon = getIcon(data);
        if (icon != null) inv.setItem(slot, applyShopLore(icon, data));
    }

    // ==========================================
    // 🎨 신규: 이미지와 동일한 가격표(Lore) 입히기
    // ==========================================
    private ItemStack applyShopLore(ItemStack originalItem, ShopItemData data) {
        ItemStack item = originalItem.clone();
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        long buyPrice = data.getBuyPrice();
        long sellPrice = data.getSellPrice();
        boolean equipment = isEquipment(data);
        boolean stackable = item.getMaxStackSize() > 1;
        List<String> lore = meta.hasLore() ? meta.getLore() : new ArrayList<>();
        lore.add("§8§m--------------------------------");

        // 구매 설정이 되어 있을 때만 표시
        if (buyPrice > 0) {
            String refusal = getRefusal(data);
            if (refusal != null) {
                lore.add("§c" + refusal);
            } else {
                if (equipment) lore.add("§9랜덤 옵션은 살 때 정해집니다.");
                lore.add("§b왼쪽 클릭: §f구매" + (stackable ? " §7/ §b쉬프트+왼쪽 클릭: §f64개 구매" : ""));
                lore.add("§a판매 가격: §e" + buyPrice + "$" + (stackable ? " §7(X64: " + (buyPrice * 64) + "$)" : ""));
                lore.add("§c서버 잔여 재고: §e" + (data.isInfiniteStock() ? "무제한" : data.getStock() + "개"));
            }
            lore.add("§8§m--------------------------------");
        }

        // 판매 설정이 되어 있을 때만 표시
        if (sellPrice > 0) {
            lore.add(equipment ? "§d아래 내 인벤토리에서 장비를 오른쪽 클릭: §f판매"
                    : "§d오른쪽 클릭: §f판매 §7/ §d쉬프트+오른쪽 클릭: §f모두 판매");
            lore.add("§c매입 가격: §e" + sellPrice + "$" + (stackable ? " §7(X64: " + (sellPrice * 64) + "$)" : ""));
            lore.add("§c서버 매입 한도: §e" + (data.isInfiniteSalesLimit() ? "무제한" : data.getSalesLimit() + "개"));
            lore.add("§8§m--------------------------------");
        }

        // 둘 다 0이면 1단계(진열) 상태임
        if (buyPrice == 0 && sellPrice == 0) {
            lore.add("§7현재 거래가 불가능한 전시 상품입니다.");
            lore.add("§8§m--------------------------------");
        }

        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    public void loadShops() {
        // 1. 기존 상점 창을 열고 있는 유저 닫기
        for (Inventory inv : shopInventories.values()) {
            for (org.bukkit.entity.HumanEntity viewer : new java.util.ArrayList<>(inv.getViewers())) {
                viewer.closeInventory();
                viewer.sendMessage("§e[시스템] 상점 데이터가 동기화되어 창이 닫혔습니다.");
            }
        }

        // 💡 [수정된 핵심 코드] 2. 복사된 '상점 설정 창'을 열고 있는 관리자들도 모두 강제 종료
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory() != null) {
                String title = p.getOpenInventory().getTitle();
                if (title.contains("§4[상점설정]") || title.contains("§4[설정]")) {
                    p.closeInventory();
                    p.sendMessage("§c[시스템] 상점 데이터가 리로드되어 설정 창이 강제로 닫혔습니다.");
                }
            }
        }

        shopInventories.clear();
        shopDataMap.clear();
        shopPools.clear();
        inventoryToShopId.clear();

        ConfigurationSection shopsSection = config.getConfigurationSection("shops");
        if (shopsSection == null) return;

        for (String shopId : shopsSection.getKeys(false)) {
            ConfigurationSection shop = shopsSection.getConfigurationSection(shopId);
            if (shop == null) continue;

            String title = shop.getString("title", "상점");
            int size = shop.getInt("size", 54);

            Inventory inv = Bukkit.createInventory(null, size, title);

            String frameType = shop.getString("frame", "line");
            String frameMaterial = shop.getString("frameMaterial", "GRAY_STAINED_GLASS_PANE");
            decorateInventory(inv, frameType, frameMaterial);

            Map<Integer, ShopItemData> slotData = new HashMap<>();

            // 🪣 이 상점의 공유 재고 풀 로드 (아이템보다 먼저 읽어야 재고 계산이 가능)
            Map<String, Long> poolMap = new HashMap<>();
            ConfigurationSection poolsSection = shop.getConfigurationSection("pools");
            if (poolsSection != null) {
                for (String poolId : poolsSection.getKeys(false)) {
                    poolMap.put(poolId, poolsSection.getLong(poolId));
                }
            }
            shopPools.put(shopId, poolMap);

            ConfigurationSection items = shop.getConfigurationSection("items");
            if (items != null) {
                for (String slotStr : items.getKeys(false)) {
                    int slot = Integer.parseInt(slotStr);
                    String itemName = items.getString(slotStr + ".itemName", "이름없음");
                    String base64 = items.getString(slotStr + ".base64");
                    String itemId = items.getString(slotStr + ".itemId");
                    long buyPrice = items.getLong(slotStr + ".buyPrice");
                    long sellPrice = items.getLong(slotStr + ".sellPrice");

                    long stock = items.getLong(slotStr + ".stock", 0);
                    long salesLimit = items.getLong(slotStr + ".salesLimit", 0);

                    String linkedItemName = items.getString(slotStr + ".linkedItem", null);
                    long linkedAmount = items.getLong(slotStr + ".linkedAmount", 0);

                    String poolId = items.getString(slotStr + ".poolId", null);
                    long poolUnits = items.getLong(slotStr + ".poolUnits", 1);

                    // 🪣 공유 매입한도 풀에 소속된 상품은 저장된 salesLimit을 무시하고 풀 기준으로 재계산
                    if (poolId != null) {
                        long units = poolUnits <= 0 ? 1 : poolUnits;
                        salesLimit = poolMap.getOrDefault(poolId, 0L) / units;
                    }

                    ShopItemData data = new ShopItemData(itemName, base64, itemId, buyPrice, sellPrice, stock, salesLimit);
                    if (getIcon(data) == null) {
                        plugin.getLogger().warning(shopId + " 상점의 " + slot + "번 칸 상품 '" + itemName + "'을(를) 읽지 못해 진열하지 않았습니다. shop.yml에는 그대로 남아 있습니다.");
                    } else {
                        data.setLinkConfig(linkedItemName, linkedAmount);
                        data.setPoolConfig(poolId, poolUnits);
                        display(inv, slot, data);
                        slotData.put(slot, data);
                    }
                }
            }
            shopInventories.put(shopId, inv);
            shopDataMap.put(shopId, slotData);
            inventoryToShopId.put(inv, shopId);
        }
    }

    // 💡 [버그 수정] 실제 클릭된 Inventory 객체로 shopId를 찾는다 (title 중복 시에도 안전)
    public String getShopIdByInventory(Inventory inv) {
        return inventoryToShopId.get(inv);
    }

    public boolean openShop(Player player, String shopId) {
        Inventory inv = shopInventories.get(shopId);
        if (inv == null) return false;
        // 그사이 장비나 재료의 설정이 바뀌었을 수 있다
        getSlotDataMap(shopId).forEach((slot, data) -> {
            if (data.getItemId() != null) display(inv, slot, data);
        });
        player.openInventory(inv);
        return true;
    }

    // ==========================================
    // 🗑 등록된 상품 삭제 (해당 슬롯을 완전히 비움)
    // ==========================================
    public boolean unregisterItem(String shopId, String itemName) {
        Inventory inv = shopInventories.get(shopId);
        ConfigurationSection shopConfig = config.getConfigurationSection("shops." + shopId);
        if (shopConfig == null || inv == null) return false;

        Map<Integer, ShopItemData> slotData = shopDataMap.get(shopId);
        if (slotData == null) return false;

        int targetSlot = -1;
        for (Map.Entry<Integer, ShopItemData> entry : slotData.entrySet()) {
            if (entry.getValue().getItemName().equals(itemName)) {
                targetSlot = entry.getKey();
                break;
            }
        }
        if (targetSlot == -1) return false;

        // 🔗 이 상품을 연동 대상으로 지정해뒀던 다른 상품이 있다면, 삭제 전에 연동을 안전하게 해제
        for (Map.Entry<Integer, ShopItemData> entry : slotData.entrySet()) {
            ShopItemData d = entry.getValue();
            if (itemName.equals(d.getLinkedItemName())) {
                d.setLinkConfig(null, 0);
                config.set("shops." + shopId + ".items." + entry.getKey() + ".linkedItem", null);
                config.set("shops." + shopId + ".items." + entry.getKey() + ".linkedAmount", null);
            }
        }

        slotData.remove(targetSlot);
        inv.setItem(targetSlot, null);
        config.set("shops." + shopId + ".items." + targetSlot, null);
        saveConfig();
        return true;
    }

    public boolean registerItem(String shopId, String itemName, int slot, String base64) {
        Inventory inv = shopInventories.get(shopId);
        ConfigurationSection shopConfig = config.getConfigurationSection("shops." + shopId);
        if (shopConfig == null || inv == null) return false;

        if (slot < 0 || slot >= inv.getSize()) return false;

        Map<Integer, ShopItemData> slotData = shopDataMap.computeIfAbsent(shopId, k -> new HashMap<>());

        for (Map.Entry<Integer, ShopItemData> entry : slotData.entrySet()) {
            if (entry.getValue().getItemName().equals(itemName) && entry.getKey() != slot) {
                return false;
            }
        }

        ItemStack item = Base64Util.itemStackFromBase64(base64);
        if (item == null){
            return false;
        }
        String itemId = idOf(item);
        ShopItemData data = new ShopItemData(itemName, base64, itemId, 0, 0, 9999, 9999);
        slotData.put(slot, data);
        display(inv, slot, data);

        config.set("shops." + shopId + ".items." + slot + ".itemName", itemName);
        config.set("shops." + shopId + ".items." + slot + ".base64", base64);
        config.set("shops." + shopId + ".items." + slot + ".itemId", itemId);
        config.set("shops." + shopId + ".items." + slot + ".buyPrice", 0);
        config.set("shops." + shopId + ".items." + slot + ".sellPrice", 0);
        config.set("shops." + shopId + ".items." + slot + ".stock", 9999);
        config.set("shops." + shopId + ".items." + slot + ".salesLimit", 9999);
        saveConfig();
        return true;
    }

    // ==========================================
    // 🆕 등록된 상품의 아이템(외형)만 교체 (가격/재고/한도 설정은 그대로 유지)
    // ==========================================
    public boolean reRegisterItem(String shopId, String itemName, int slot, String newBase64) {
        Inventory inv = shopInventories.get(shopId);
        ConfigurationSection shopConfig = config.getConfigurationSection("shops." + shopId);
        if (shopConfig == null || inv == null) return false;

        if (slot < 0 || slot >= inv.getSize()) return false;

        Map<Integer, ShopItemData> slotData = shopDataMap.get(shopId);
        if (slotData == null) return false;

        ShopItemData existing = slotData.get(slot);
        if (existing == null || !existing.getItemName().equals(itemName)) return false;

        ItemStack newItem = Base64Util.itemStackFromBase64(newBase64);
        if (newItem == null) return false;

        String itemId = idOf(newItem);
        ShopItemData updated = new ShopItemData(itemName, newBase64, itemId,
                existing.getBuyPrice(), existing.getSellPrice(), existing.getStock(), existing.getSalesLimit());
        updated.setLinkConfig(existing.getLinkedItemName(), existing.getLinkedAmount());
        updated.setPoolConfig(existing.getPoolId(), existing.getPoolUnitsPerItem());
        slotData.put(slot, updated);
        display(inv, slot, updated);

        config.set("shops." + shopId + ".items." + slot + ".base64", newBase64);
        config.set("shops." + shopId + ".items." + slot + ".itemId", itemId);
        saveConfig();
        return true;
    }

    public boolean setBuyConfig(String shopId, String itemName, long buyPrice, long stock) {
        Inventory inv = shopInventories.get(shopId);
        ConfigurationSection shopConfig = config.getConfigurationSection("shops." + shopId);
        if (shopConfig == null || inv == null) return false;

        Map<Integer, ShopItemData> slotData = shopDataMap.get(shopId);
        if (slotData == null) return false;

        int targetSlot = -1;
        ShopItemData targetData = null;

        for (Map.Entry<Integer, ShopItemData> entry : slotData.entrySet()) {
            if (entry.getValue().getItemName().equals(itemName)) {
                targetSlot = entry.getKey();
                targetData = entry.getValue();
                break;
            }
        }
        if (targetSlot == -1 || targetData == null) return false;

        targetData.setBuyConfig(buyPrice,stock);

        display(inv, targetSlot, targetData);

        config.set("shops." + shopId + ".items." + targetSlot + ".buyPrice", buyPrice);
        config.set("shops." + shopId + ".items." + targetSlot + ".stock", stock);
        saveConfig();
        return true;
    }

    public boolean setSellConfig(String shopId, String itemName, long sellPrice, long salesLimit) {
        Inventory inv = shopInventories.get(shopId);
        ConfigurationSection shopConfig = config.getConfigurationSection("shops." + shopId);
        if (shopConfig == null || inv == null) return false;

        Map<Integer, ShopItemData> slotData = shopDataMap.get(shopId);
        if (slotData == null) return false;

        int targetSlot = -1;
        ShopItemData targetData = null;

        for (Map.Entry<Integer, ShopItemData> entry : slotData.entrySet()) {
            if (entry.getValue().getItemName().equals(itemName)) {
                targetSlot = entry.getKey();
                targetData = entry.getValue();
                break;
            }
        }
        if (targetSlot == -1 || targetData == null) return false;

        targetData.setSellConfig(sellPrice, salesLimit);

        display(inv, targetSlot, targetData);

        config.set("shops." + shopId + ".items." + targetSlot + ".sellPrice", sellPrice);
        config.set("shops." + shopId + ".items." + targetSlot + ".salesLimit", salesLimit);
        saveConfig();
        return true;
    }

    // ==========================================
    // 🔗 아이템 연동 설정 (A 소모 시 B도 함께 소모)
    // ==========================================
    public boolean setLinkConfig(String shopId, String itemName, String linkedItemName, long linkedAmount) {
        Inventory inv = shopInventories.get(shopId);
        ConfigurationSection shopConfig = config.getConfigurationSection("shops." + shopId);
        if (shopConfig == null || inv == null) return false;

        Map<Integer, ShopItemData> slotData = shopDataMap.get(shopId);
        if (slotData == null) return false;

        int targetSlot = -1;
        ShopItemData targetData = null;
        for (Map.Entry<Integer, ShopItemData> entry : slotData.entrySet()) {
            if (entry.getValue().getItemName().equals(itemName)) {
                targetSlot = entry.getKey();
                targetData = entry.getValue();
                break;
            }
        }
        if (targetSlot == -1 || targetData == null) return false;

        // 연동 해제(null)가 아니라면: 자기참조 금지 + 대상이 같은 상점에 실제로 존재하는지 검증
        if (linkedItemName != null) {
            if (linkedItemName.equals(itemName)) return false;

            boolean targetExists = false;
            for (ShopItemData d : slotData.values()) {
                if (d.getItemName().equals(linkedItemName)) {
                    targetExists = true;
                    break;
                }
            }
            if (!targetExists) return false;
        } else {
            linkedAmount = 0;
        }

        targetData.setLinkConfig(linkedItemName, linkedAmount);

        config.set("shops." + shopId + ".items." + targetSlot + ".linkedItem", linkedItemName);
        config.set("shops." + shopId + ".items." + targetSlot + ".linkedAmount", linkedAmount);
        saveConfig();
        return true;
    }

    // 💡 [버그 수정] title이 아니라 shopId로 조회 (같은 title을 가진 상점이 여러 개여도 안전)
    public Integer findSlotByItemName(String shopId, String itemName) {
        Map<Integer, ShopItemData> slotData = shopDataMap.get(shopId);
        if (slotData == null) return null;
        for (Map.Entry<Integer, ShopItemData> entry : slotData.entrySet()) {
            if (entry.getValue().getItemName().equals(itemName)) return entry.getKey();
        }
        return null;
    }

    // ==========================================
    // 🪣 공유 매입한도 풀 (예: 다이아몬드 1개 vs 다이아몬드블럭 9개가 같은 매입 가능 총량을 공유)
    // ==========================================
    public long getPoolAmount(String shopId, String poolId) {
        return shopPools.getOrDefault(shopId, Collections.emptyMap()).getOrDefault(poolId, 0L);
    }

    // 관리자가 풀의 원재료 총량을 직접 설정 (예: 다이아몬드원석 215)
    public boolean setPoolAmount(String shopId, String poolId, long amount) {
        ConfigurationSection shopConfig = config.getConfigurationSection("shops." + shopId);
        if (shopConfig == null) return false;

        Map<String, Long> pools = shopPools.computeIfAbsent(shopId, k -> new HashMap<>());
        pools.put(poolId, amount);

        config.set("shops." + shopId + ".pools." + poolId, amount);
        saveConfig();

        syncPoolItems(shopId, poolId, shopInventories.get(shopId));
        return true;
    }

    // 상품을 특정 풀에 연결 (poolId=null이면 연결 해제, 이후 재고는 /상점 구매설정 으로 다시 독립 설정해야 함)
    public boolean setPoolConfig(String shopId, String itemName, String poolId, long unitsPerItem) {
        Inventory inv = shopInventories.get(shopId);
        ConfigurationSection shopConfig = config.getConfigurationSection("shops." + shopId);
        if (shopConfig == null || inv == null) return false;

        Map<Integer, ShopItemData> slotData = shopDataMap.get(shopId);
        if (slotData == null) return false;

        int targetSlot = -1;
        ShopItemData targetData = null;
        for (Map.Entry<Integer, ShopItemData> entry : slotData.entrySet()) {
            if (entry.getValue().getItemName().equals(itemName)) {
                targetSlot = entry.getKey();
                targetData = entry.getValue();
                break;
            }
        }
        if (targetSlot == -1 || targetData == null) return false;

        if (poolId != null && unitsPerItem <= 0) return false;

        targetData.setPoolConfig(poolId, poolId == null ? 1 : unitsPerItem);

        config.set("shops." + shopId + ".items." + targetSlot + ".poolId", poolId);
        config.set("shops." + shopId + ".items." + targetSlot + ".poolUnits", poolId == null ? null : unitsPerItem);
        saveConfig();

        if (poolId != null) {
            long poolAmount = getPoolAmount(shopId, poolId);
            targetData.setPooledSalesLimit(poolAmount / targetData.getPoolUnitsPerItem());
        }
        syncItemData(shopId, targetSlot, targetData, inv);
        return true;
    }

    // 매입(판매): 풀에서 units만큼 차감하고, 이 풀을 쓰는 모든 상품의 매입한도를 재계산
    public boolean consumePool(String shopId, String poolId, long units, Inventory inv) {
        Map<String, Long> pools = shopPools.computeIfAbsent(shopId, k -> new HashMap<>());
        long current = pools.getOrDefault(poolId, 0L);
        if (units > current) return false;

        long updated = current - units;
        pools.put(poolId, updated);

        config.set("shops." + shopId + ".pools." + poolId, updated);
        saveSoon();

        syncPoolItems(shopId, poolId, inv);
        return true;
    }

    // 풀에 units만큼 되돌림 (매입한도 수동 회복 등에 사용 가능한 관리용 유틸리티)
    public void restockPool(String shopId, String poolId, long units, Inventory inv) {
        Map<String, Long> pools = shopPools.computeIfAbsent(shopId, k -> new HashMap<>());
        long updated = pools.getOrDefault(poolId, 0L) + units;
        pools.put(poolId, updated);

        config.set("shops." + shopId + ".pools." + poolId, updated);
        saveConfig();

        syncPoolItems(shopId, poolId, inv);
    }

    // 같은 풀을 쓰는 모든 상품의 표시 매입한도를 재계산하고 GUI/설정에 반영
    private void syncPoolItems(String shopId, String poolId, Inventory inv) {
        Map<Integer, ShopItemData> slotData = shopDataMap.get(shopId);
        if (slotData == null || inv == null) return;

        long poolAmount = getPoolAmount(shopId, poolId);

        for (Map.Entry<Integer, ShopItemData> entry : slotData.entrySet()) {
            ShopItemData d = entry.getValue();
            if (poolId.equals(d.getPoolId())) {
                long units = Math.max(1, d.getPoolUnitsPerItem());
                d.setPooledSalesLimit(poolAmount / units);
                syncItemData(shopId, entry.getKey(), d, inv);
            }
        }
    }

    private static final int ROW = 9;
    private static final int MAX_SIZE = 54;

    /** 제목, 크기, 틀처럼 상점 자체의 값. 고쳐도 상점은 바뀌지 않는다. 없는 상점이면 null. */
    public ConfigurationSection getLook(String shopId) {
        ConfigurationSection shop = config.getConfigurationSection("shops." + shopId);
        if (shop == null) return null;
        ConfigurationSection look = new YamlConfiguration();
        look.set("title", shop.getString("title", "상점"));
        look.set("size", shop.getInt("size", MAX_SIZE));
        look.set("frame", shop.getString("frame", "line"));
        look.set("frameMaterial", shop.getString("frameMaterial", "GRAY_STAINED_GLASS_PANE"));
        return look;
    }

    /**
     * 상점 자체의 값을 바꾼다. 열려 있던 상점 창은 닫힌다.
     *
     * @throws IllegalArgumentException 없는 상점이거나 쓸 수 없는 값이면. 이때는 아무것도 바뀌지 않는다
     */
    public void changeLook(String shopId, Consumer<ConfigurationSection> edit) {
        ConfigurationSection look = getLook(shopId);
        if (look == null) throw new IllegalArgumentException("존재하지 않는 상점입니다: " + shopId);
        edit.accept(look);

        int size = look.getInt("size");
        if (size < ROW || size > MAX_SIZE || size % ROW != 0) {
            throw new IllegalArgumentException("상점 크기는 9부터 54까지 9의 배수여야 합니다.");
        }
        // 읽을 수 없어서 창에 보이지 않는 상품도 파일에는 남아 있으므로 파일에서 찾는다
        ConfigurationSection items = config.getConfigurationSection("shops." + shopId + ".items");
        if (items != null) {
            for (String slot : items.getKeys(false)) {
                int index = Integer.parseInt(slot);
                if (index < size) continue;
                String name = items.getString(slot + ".itemName", "이름없음");
                boolean hidden = !getSlotDataMap(shopId).containsKey(index);
                throw new IllegalArgumentException("줄어들 칸에 상품이 있습니다: " + name + " (" + slot + "번 칸). "
                        + (hidden ? "읽을 수 없는 상품이라 창에는 보이지 않습니다. 서버를 끄고 shop.yml에서 지워 주세요." : "먼저 옮기거나 지워 주세요."));
            }
        }
        look.set("title", look.getString("title", "상점").replace("&", "§"));
        look.getValues(false).forEach((key, value) -> config.set("shops." + shopId + "." + key, value));
        saveConfig();
        loadShops();
    }

    public boolean changeShopFrame(String shopId, String newFrameType) {
        if (!shopInventories.containsKey(shopId)) return false;
        config.set("shops." + shopId + ".frame", newFrameType);
        saveConfig();
        loadShops();
        return true;
    }

    public boolean changeFrameMaterial(String shopId, org.bukkit.Material mat) {
        if (!shopInventories.containsKey(shopId)) return false;
        config.set("shops." + shopId + ".frameMaterial", mat.name());
        saveConfig();
        loadShops();
        return true;
    }

    public Set<String> getShopIds() {
        if (config.getConfigurationSection("shops") == null) return Collections.emptySet();
        return config.getConfigurationSection("shops").getKeys(false);
    }

    // ==========================================
    // 저장
    // ==========================================

    /** 거래가 이어질 때마다 파일 전체를 쓰지 않도록, 1초 동안의 거래를 모아 저장한다. */
    private void saveSoon() {
        if (tradeSave == null) tradeSave = Bukkit.getScheduler().runTaskLater(plugin, this::saveConfig, TRADE_SAVE_TICKS);
    }

    public void saveConfig() {
        cancelTradeSave();
        // 이 저장 요청의 순번. 비동기 작업들이 스레드풀에서 뒤섞여 실행되더라도,
        // writtenSeq보다 작은(=더 오래된) 스냅샷은 실제 쓰기 단계에서 조용히 버려진다.
        long seq = saveSeq.incrementAndGet();
        YamlConfiguration snapshot = copyOf(config);
        if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> write(seq, snapshot));
        } else {
            write(seq, snapshot);
        }
    }

    /** 파일을 바로 읽거나 복사하기 전에 쓴다. */
    private void saveNow() {
        cancelTradeSave();
        write(saveSeq.incrementAndGet(), copyOf(config));
    }

    private void cancelTradeSave() {
        if (tradeSave != null) tradeSave.cancel();
        tradeSave = null;
    }

    /** 글자로 바꾸는 일은 오래 걸려서 다른 스레드에서 한다. 그사이 거래로 값이 바뀌어도 섞이지 않게 복사해 둔다. */
    private static YamlConfiguration copyOf(FileConfiguration source) {
        YamlConfiguration copy = new YamlConfiguration();
        copy.options().setHeader(source.options().getHeader());
        copy.options().setFooter(source.options().getFooter());
        for (String path : source.getKeys(true)) {
            if (source.isConfigurationSection(path)) copy.createSection(path);
            else copy.set(path, source.get(path));
            copy.setComments(path, source.getComments(path));
            copy.setInlineComments(path, source.getInlineComments(path));
        }
        return copy;
    }

    private void write(long seq, YamlConfiguration snapshot) {
        synchronized (saveLock) {
            if (seq <= writtenSeq) return; // 이미 더 최신 데이터가 기록됨 → 이 스냅샷은 스킵
            try {
                Path target = file.toPath();
                Path temp = target.resolveSibling(file.getName() + ".tmp");
                Files.writeString(temp, snapshot.saveToString(), StandardCharsets.UTF_8);
                try {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
                }
                writtenSeq = seq;
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "shop.yml을 저장하지 못했습니다.", e);
            }
        }
    }

    /** 읽을 수 없는 파일은 빈 상점으로 덮어쓰기 전에 따로 남긴다. */
    private YamlConfiguration readFile() {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            File broken = new File(plugin.getDataFolder(), "shop-broken-" + System.currentTimeMillis() + ".yml");
            plugin.getLogger().log(Level.SEVERE, "shop.yml을 읽지 못해 빈 상점으로 시작합니다. 원래 파일은 " + broken.getName() + "에 남깁니다.", e);
            try {
                Files.copy(file.toPath(), broken.toPath());
            } catch (IOException copyFailed) {
                plugin.getLogger().log(Level.SEVERE, broken.getName() + "을(를) 만들지 못했습니다.", copyFailed);
            }
        }
        return yaml;
    }

    public void reloadFromDisk() {
        // 💡 메모리에 있는 최신 상태를 디스크에 먼저 강제로 반영한 뒤에 다시 읽어서,
        // 리로드 시점에 대기 중이던 거래 데이터가 사라지는 일이 없도록 한다.
        saveNow();

        // 안전하게 최신화된 파일을 다시 메모리로 로드
        this.config = readFile();
        loadShops();
    }

    /** 이름표로 구분하는 상품은 base64 없이 이름만 있어도 된다. */
    private static boolean hasItem(ConfigurationSection shops, String shopId, String slot) {
        String path = shopId + ".items." + slot;
        return shops.isString(path + ".base64") || shops.isString(path + ".itemId");
    }

    private void decorateInventory(Inventory inv, String frameType, String materialName) {
        if (frameType == null || frameType.equalsIgnoreCase("none")) return;

        org.bukkit.Material mat = org.bukkit.Material.GRAY_STAINED_GLASS_PANE;
        try { if (materialName != null) mat = org.bukkit.Material.valueOf(materialName.toUpperCase()); }
        catch (IllegalArgumentException ignored) {}

        ItemStack frameItem = new ItemStack(mat);
        org.bukkit.inventory.meta.ItemMeta meta = frameItem.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(" ");
            meta.setHideTooltip(true);
            frameItem.setItemMeta(meta);
        }

        int size = inv.getSize();

        int downStart = size - 18;
        int downEnd = size - 10;

        switch (frameType.toLowerCase()) {
            case "upline":
                for (int i = 9; i <= 17; i++) if (i < size) inv.setItem(i, frameItem);
                break;
            case "downline":
                for (int i = downStart; i <= downEnd; i++) if (i >= 0 && i < size) inv.setItem(i, frameItem);
                break;
            case "line":
                for (int i = 9; i <= 17; i++) if (i < size) inv.setItem(i, frameItem);
                for (int i = downStart; i <= downEnd; i++) if (i >= 0 && i < size) inv.setItem(i, frameItem);
                break;
            case "border":
                for (int i = 0; i < size; i++) {
                    if (i < 9 || i >= size - 9 || i % 9 == 0 || (i + 1) % 9 == 0) inv.setItem(i, frameItem);
                }
                break;
        }
    }

    // 💡 [버그 수정] shopId 기준으로 관리되는 상점인지 확인 (title 중복과 무관)
    public boolean isManagedShop(String shopId) { return shopDataMap.containsKey(shopId); }
    public ShopItemData getItemData(String shopId, int slot) {
        Map<Integer, ShopItemData> slotData = shopDataMap.get(shopId);
        return slotData != null ? slotData.get(slot) : null;
    }

    // ==========================================
    // 🆕 상점설정 UI 지원용 조회 메서드
    // ==========================================

    public Inventory getShopInventory(String shopId) {
        return shopInventories.get(shopId);
    }

    public String getShopTitleById(String shopId) {
        ConfigurationSection shopConfig = config.getConfigurationSection("shops." + shopId);
        return shopConfig != null ? shopConfig.getString("title", "상점") : null;
    }

    public Map<Integer, ShopItemData> getSlotDataMap(String shopId) {
        Map<Integer, ShopItemData> data = shopDataMap.get(shopId);
        return data != null ? Collections.unmodifiableMap(data) : Collections.emptyMap();
    }

    // ==========================================
    // 인게임 상점 생성
    // ==========================================
    public boolean createShop(String shopId, int size, String frameType, String title) {
        if (config.contains("shops." + shopId)) return false;

        config.set("shops." + shopId + ".title", title);
        config.set("shops." + shopId + ".size", size);
        config.set("shops." + shopId + ".frame", frameType);
        config.set("shops." + shopId + ".frameMaterial", "GRAY_STAINED_GLASS_PANE");
        config.createSection("shops." + shopId + ".items");

        saveConfig();
        loadShops();
        return true;
    }

    // ==========================================
    // 🆕 상점 복사 (품목/가격/재고/연동/재고풀 전부 포함)
    // ==========================================
    public boolean copyShop(String sourceShopId, String newShopId, String newTitle) {
        ConfigurationSection sourceSection = config.getConfigurationSection("shops." + sourceShopId);
        if (sourceSection == null) return false; // 원본 상점 없음
        if (config.contains("shops." + newShopId)) return false; // 새 상점 이름이 이미 존재함

        // 아이템/재고풀/프레임/사이즈 등 상점 전체를 깊은 복사
        Map<String, Object> copiedValues = sourceSection.getValues(true);
        config.createSection("shops." + newShopId, copiedValues);

        // 💡 [중요] 복사본은 원본과 다른 title을 가져야 GUI에서 서로 구분됨
        config.set("shops." + newShopId + ".title", newTitle);

        saveConfig();
        loadShops();
        return true;
    }

    // ==========================================
    // 인게임 상점 삭제
    // ==========================================
    public boolean deleteShop(String shopId) {
        if (!config.contains("shops." + shopId)) return false;

        config.set("shops." + shopId, null);

        saveConfig();
        loadShops();
        return true;
    }

    // 💡 [버그 수정] title로 shopId를 역추적하지 않고, shopId를 그대로 받는다.
    // (제목이 같은 상점이 여러 개 있으면 title 검색은 항상 먼저 매칭되는 하나만 찾아서,
    //  실제로는 다른 상점에서 거래했는데 엉뚱한 상점의 config가 갱신되는 문제가 있었음)
    public void syncItemData(String shopId, int slot, ShopItemData data, Inventory inv) {
        display(inv, slot, data);

        if (config.contains("shops." + shopId)) {
            config.set("shops." + shopId + ".items." + slot + ".stock", data.getStock());
            config.set("shops." + shopId + ".items." + slot + ".salesLimit", data.getSalesLimit());
            saveSoon();
        }
    }
    // ==========================================
    // 🆕 상점 데이터 간편 추출 (shop_prices.yml 생성)
    // ==========================================
    public void exportShopList(org.bukkit.command.CommandSender sender) {
        File listFile = new File(plugin.getDataFolder(), "shop_prices.yml");
        YamlConfiguration listConfig = new YamlConfiguration();

        ConfigurationSection shopsSection = config.getConfigurationSection("shops");
        if (shopsSection == null) {
            sender.sendMessage("§c추출할 상점 데이터가 없습니다.");
            return;
        }

        for (String shopId : shopsSection.getKeys(false)) {
            // 경로 오류 수정됨
            ConfigurationSection items = shopsSection.getConfigurationSection(shopId + ".items");
            if (items == null) continue;

            for (String slotStr : items.getKeys(false)) {
                String itemName = items.getString(slotStr + ".itemName", "이름없음");

                // 💡 아이템 이름이 아닌 '기존 슬롯 번호'를 고유 Key로 사용하여 데이터 증발 완벽 방지
                String path = "shops." + shopId + "." + slotStr;
                listConfig.set(path + ".itemName", itemName);
                listConfig.set(path + ".newSlot", Integer.parseInt(slotStr)); // 위치를 바꾸고 싶을 때 수정할 항목
                listConfig.set(path + ".buyPrice", items.getLong(slotStr + ".buyPrice"));
                listConfig.set(path + ".sellPrice", items.getLong(slotStr + ".sellPrice"));
                listConfig.set(path + ".stock", items.getLong(slotStr + ".stock"));
                listConfig.set(path + ".salesLimit", items.getLong(slotStr + ".salesLimit"));

                // 🔗 연동 아이템 (없으면 필드 자체가 안 생김)
                String linkedItem = items.getString(slotStr + ".linkedItem", null);
                if (linkedItem != null) {
                    listConfig.set(path + ".linkedItem", linkedItem);
                    listConfig.set(path + ".linkedAmount", items.getLong(slotStr + ".linkedAmount", 0));
                }

                // 🪣 공유 매입한도 풀 (없으면 필드 자체가 안 생김, 있으면 salesLimit 값은 병합 시 무시됨)
                String poolId = items.getString(slotStr + ".poolId", null);
                if (poolId != null) {
                    listConfig.set(path + ".poolId", poolId);
                    listConfig.set(path + ".poolUnits", items.getLong(slotStr + ".poolUnits", 1));
                }
            }

            // 🪣 이 상점의 공유 재고 풀 총량도 함께 추출 (파일에서 직접 수정 가능하도록)
            ConfigurationSection poolsSection = shopsSection.getConfigurationSection(shopId + ".pools");
            if (poolsSection != null) {
                for (String poolId : poolsSection.getKeys(false)) {
                    listConfig.set("pools." + shopId + "." + poolId, poolsSection.getLong(poolId));
                }
            }
        }

        try {
            listConfig.save(listFile);
            sender.sendMessage("§ashop_prices.yml 파일이 성공적으로 생성되었습니다!");
            sender.sendMessage("§7(위치를 변경하려면 'newSlot' 값을, 가격/재고를 변경하려면 해당 값을 수정한 뒤 /상점 리스트병합 을 사용하세요.)");
            sender.sendMessage("§7(연동: linkedItem/linkedAmount, 재고풀: poolId/poolUnits, 풀 총량: 'pools' 섹션도 함께 수정 가능합니다.)");
        } catch (java.io.IOException e) {
            sender.sendMessage("§cshop_prices.yml 파일 저장 중 오류가 발생했습니다.");
            e.printStackTrace();
        }
    }

    // ==========================================
    // 🆕 상점 데이터 병합 및 백업 (기존 shop.yml 덮어쓰기)
    // ==========================================
    public void mergeShopList(org.bukkit.command.CommandSender sender) {
        File listFile = new File(plugin.getDataFolder(), "shop_prices.yml");
        if (!listFile.exists()) {
            sender.sendMessage("§cshop_prices.yml 파일이 존재하지 않습니다. 먼저 /상점 리스트추출 을 사용하세요.");
            return;
        }

        YamlConfiguration listConfig = YamlConfiguration.loadConfiguration(listFile);
        ConfigurationSection listShops = listConfig.getConfigurationSection("shops");
        if (listShops == null) {
            sender.sendMessage("§cshop_prices.yml에 병합할 상점 데이터가 없습니다.");
            return;
        }

        // 1. 기존 shop.yml 백업 생성 (log/년-월-일-시shop.yml)
        File logFolder = new File(plugin.getDataFolder(), "log");
        if (!logFolder.exists()) logFolder.mkdirs();

        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd-HH");
        String dateStr = sdf.format(new java.util.Date());
        File backupFile = new File(logFolder, dateStr + "shop.yml");

        saveNow(); // 아직 쓰지 않은 거래도 백업에 넣는다
        try {
            java.nio.file.Files.copy(file.toPath(), backupFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            sender.sendMessage("§a기존 상점 데이터가 백업되었습니다: log/" + backupFile.getName());
        } catch (java.io.IOException e) {
            sender.sendMessage("§c백업 파일 생성 중 오류가 발생했습니다. 데이터 보호를 위해 병합을 취소합니다.");
            e.printStackTrace();
            return;
        }

        ConfigurationSection oldShops = config.getConfigurationSection("shops");
        if (oldShops == null) return;

        // 2. 기존 파일에서 Base64 데이터만 안전하게 임시 저장 (Map<상점ID, Map<기존슬롯, Base64>>)
        Map<String, Map<String, String>> base64Map = new HashMap<>();
        for (String shopId : oldShops.getKeys(false)) {
            ConfigurationSection items = oldShops.getConfigurationSection(shopId + ".items");
            if (items == null) continue;

            Map<String, String> itemMap = new HashMap<>();
            for (String slotStr : items.getKeys(false)) {
                String base64 = items.getString(slotStr + ".base64");
                if (base64 != null) {
                    itemMap.put(slotStr, base64);
                }
            }
            base64Map.put(shopId, itemMap);
        }

        // 3. shop_prices.yml 데이터를 기준으로 덮어쓰기
        int mergedCount = 0;
        int skippedCount = 0;

        for (String shopId : listShops.getKeys(false)) {
            ConfigurationSection shopItems = listShops.getConfigurationSection(shopId);
            if (shopItems == null) continue;

            // 💡 [변경] 무조건 초기화하지 않고, 기존 아이템을 전부 Map으로 복사해 둔 뒤
            // shop_prices.yml에 있는 항목만 갱신/이동시키고 나머지는 그대로 보존한다.
            Map<String, Object> mergedItems = new java.util.LinkedHashMap<>();
            ConfigurationSection existingItems = oldShops.getConfigurationSection(shopId + ".items");
            if (existingItems != null) {
                for (String slotStr : existingItems.getKeys(false)) {
                    ConfigurationSection itemSec = existingItems.getConfigurationSection(slotStr);
                    if (itemSec != null) {
                        mergedItems.put(slotStr, itemSec.getValues(true));
                    }
                }
            }

            // 옮길 상품을 먼저 모두 빼 둔다. 하나씩 빼면 두 상품의 자리를 맞바꿀 때 방금 옮긴 상품이 지워진다
            shopItems.getKeys(false).stream().filter(slot -> hasItem(oldShops, shopId, slot)).forEach(mergedItems::remove);

            for (String oldSlotStr : shopItems.getKeys(false)) {
                ConfigurationSection itemData = shopItems.getConfigurationSection(oldSlotStr);
                if (itemData == null) continue;

                String itemName = itemData.getString("itemName", "이름없음");
                int newSlot = itemData.getInt("newSlot", Integer.parseInt(oldSlotStr)); // 변경된 슬롯 읽기
                long buyPrice = itemData.getLong("buyPrice");
                long sellPrice = itemData.getLong("sellPrice");
                long stock = itemData.getLong("stock");
                long salesLimit = itemData.getLong("salesLimit");

                // 🔗 연동 / 🪣 재고풀 필드도 함께 읽음 (없으면 null/기본값)
                String linkedItem = itemData.getString("linkedItem", null);
                long linkedAmount = itemData.getLong("linkedAmount", 0);
                String poolId = itemData.getString("poolId", null);
                long poolUnits = itemData.getLong("poolUnits", 1);

                // 기존 슬롯 번호를 이용해 무조건 안전하게 Base64 매칭
                String base64 = null;
                if (base64Map.containsKey(shopId) && base64Map.get(shopId).containsKey(oldSlotStr)) {
                    base64 = base64Map.get(shopId).get(oldSlotStr);
                }

                String itemId = oldShops.getString(shopId + ".items." + oldSlotStr + ".itemId");

                if (hasItem(oldShops, shopId, oldSlotStr)) {
                    String newSlotKey = String.valueOf(newSlot);

                    // 💡 슬롯 번호가 겹치면 shop_prices.yml 쪽이 우선이므로 경고만 남기고 덮어씀
                    if (mergedItems.containsKey(newSlotKey)) {
                        sender.sendMessage("§e[!] [" + shopId + "] 슬롯 " + newSlotKey + " 번호가 중복되어 shop_prices.yml의 '" + itemName + "' 항목이 우선 적용됩니다.");
                    }

                    Map<String, Object> itemMap = new java.util.LinkedHashMap<>();
                    itemMap.put("itemName", itemName);
                    itemMap.put("base64", base64);
                    if (itemId != null) itemMap.put("itemId", itemId);
                    itemMap.put("buyPrice", buyPrice);
                    itemMap.put("sellPrice", sellPrice);
                    itemMap.put("stock", stock);
                    itemMap.put("salesLimit", salesLimit);
                    if (linkedItem != null) {
                        itemMap.put("linkedItem", linkedItem);
                        itemMap.put("linkedAmount", linkedAmount);
                    }
                    if (poolId != null) {
                        itemMap.put("poolId", poolId);
                        itemMap.put("poolUnits", poolUnits);
                    }

                    mergedItems.put(newSlotKey, itemMap);
                    mergedCount++;
                } else {
                    skippedCount++;
                    String warn = "[" + shopId + "] 상점의 슬롯 " + oldSlotStr + "(" + itemName + ") Base64 데이터를 찾지 못해 누락되었습니다. (shop_prices.yml에서 슬롯 번호를 직접 추가/변경했을 가능성이 있습니다 - 병합은 새 아이템 추가가 아니라 기존 아이템의 수정만 지원합니다)";
                    plugin.getLogger().warning(warn);
                    sender.sendMessage("§c[!] " + warn);
                    // 💡 매칭 실패 시 원본 슬롯은 건드리지 않고 그대로 둔다 (mergedItems에서 제거하지 않음)
                }
            }

            // 💡 최종적으로 이 상점의 items 섹션을 mergedItems(보존된 기존 항목 + 병합된 항목)로 통째로 교체
            config.set("shops." + shopId + ".items", null);
            if (!mergedItems.isEmpty()) {
                config.createSection("shops." + shopId + ".items", mergedItems);
            }
        }

        // 🪣 shop_prices.yml에 담긴 공유 재고 풀 총량도 함께 병합
        ConfigurationSection listPools = listConfig.getConfigurationSection("pools");
        if (listPools != null) {
            for (String poolShopId : listPools.getKeys(false)) {
                ConfigurationSection shopPoolsSection = listPools.getConfigurationSection(poolShopId);
                if (shopPoolsSection == null) continue;

                config.set("shops." + poolShopId + ".pools", null); // 기존 풀 초기화 후 재구성
                for (String poolId : shopPoolsSection.getKeys(false)) {
                    config.set("shops." + poolShopId + ".pools." + poolId, shopPoolsSection.getLong(poolId));
                }
            }
        }

        // 4. 저장 및 리로드
        saveConfig();
        loadShops();

        if (mergedCount == 0) {
            sender.sendMessage("§c[!] 병합된 상품이 하나도 없습니다! shop_prices.yml의 슬롯 번호/상점이름이 실제 shop.yml과 일치하는지 확인해주세요.");
        } else {
            sender.sendMessage("§a성공적으로 " + mergedCount + "개 상품이 병합되어 실시간으로 반영되었습니다! §7(연동/재고풀 설정 포함)"
                    + (skippedCount > 0 ? " §c(" + skippedCount + "개는 누락되어 제외됨, 위 경고 확인)" : ""));
        }
    }
}