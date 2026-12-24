package org.farmPlugin.bankSystem.stock;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.farmPlugin.bankSystem.BankManager;
import org.farmPlugin.bankSystem.BankSystem;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class StockManager {
    private final BankSystem plugin;
    private final BankManager bankManager;
    private File file;
    private FileConfiguration config;

    private final Map<String, StockData> stocks = new LinkedHashMap<>();
    private final Map<UUID, Map<String, Integer>> portfolios = new HashMap<>();
    private final Map<UUID, Map<String, Long>> avgBuyPrices = new HashMap<>();
    private final Map<UUID, Map<String, List<PurchaseEntry>>> purchaseHistory = new HashMap<>();
    private BukkitTask stockTask;

    private static final int PURCHASE_HISTORY_SIZE = 5;

    private static class PurchaseEntry {
        final long price;
        final int amount;
        final long timestamp;
        PurchaseEntry(long price, int amount, long timestamp) {
            this.price = price; this.amount = amount; this.timestamp = timestamp;
        }
    }

    private int updateIntervalSeconds;
    private int secondsUntilUpdate;
    private boolean isMarketOpen = false;

    private static final int MAX_HOLDING_PER_STOCK = 300;

    public StockManager(BankSystem plugin, BankManager bankManager) {
        this.plugin = plugin;
        this.bankManager = bankManager;
        loadStocks();
        startTask();
    }

    public BankSystem getPlugin() { return plugin; }
    public boolean isMarketOpen() { return isMarketOpen; }
    public void setMarketOpen(boolean marketOpen) { this.isMarketOpen = marketOpen; }

    public void loadStocks() {
        stocks.clear(); portfolios.clear(); avgBuyPrices.clear(); purchaseHistory.clear();
        file = new File(plugin.getDataFolder(), "stock.yml");
        if (!file.exists()) plugin.saveResource("stock.yml", false);
        config = YamlConfiguration.loadConfiguration(file);

        ConfigurationSection stockSection = config.getConfigurationSection("stocks");
        if (stockSection != null) {
            for (String key : stockSection.getKeys(false)) {
                ItemStack icon = stockSection.getItemStack(key + ".icon");
                if (icon == null) icon = new ItemStack(Material.PAPER);

                int slot = stockSection.getInt(key + ".slot", 0);
                long current = stockSection.getLong(key + ".current-price", 1000);
                long prev = stockSection.getLong(key + ".previous-price", current);
                long min = stockSection.getLong(key + ".min-price", 100);
                long max = stockSection.getLong(key + ".max-price", 100000);
                double vol = stockSection.getDouble(key + ".volatility", 0.1);

                long initial = stockSection.getLong(key + ".initial-price", current);
                boolean isLev = stockSection.getBoolean(key + ".is-leverage", false);
                int drops = stockSection.getInt(key + ".consecutive-drops", 0);

                StockData data = new StockData(key, icon, slot, current, prev, min, max, vol, initial, isLev);
                data.setConsecutiveDrops(drops);
                data.loadPriceHistory(stockSection.getLongList(key + ".price-history"));
                stocks.put(key, data);
            }
        }

        ConfigurationSection portSection = config.getConfigurationSection("portfolios");
        if (portSection != null) {
            for (String uuidStr : portSection.getKeys(false)) {
                UUID uuid = UUID.fromString(uuidStr);
                ConfigurationSection userSection = portSection.getConfigurationSection(uuidStr);
                Map<String, Integer> userStocks = new HashMap<>();
                Map<String, Long> userAvgPrices = new HashMap<>();
                Map<String, List<PurchaseEntry>> userHistory = new HashMap<>();

                for (String portfolioKey : userSection.getKeys(false)) {
                    if (userSection.isConfigurationSection(portfolioKey)) {
                        ConfigurationSection holding = userSection.getConfigurationSection(portfolioKey);
                        int amount = holding.getInt("amount", 0);
                        long avgPrice = holding.getLong("avg-price", 0);
                        if (amount > 0) {
                            userStocks.put(portfolioKey, amount);
                            userAvgPrices.put(portfolioKey, avgPrice);

                            List<PurchaseEntry> entries = new ArrayList<>();
                            for (String raw : holding.getStringList("history")) {
                                String[] parts = raw.split(":");
                                if (parts.length == 3) {
                                    try {
                                        entries.add(new PurchaseEntry(Long.parseLong(parts[0]), Integer.parseInt(parts[1]), Long.parseLong(parts[2])));
                                    } catch (NumberFormatException ignored) {}
                                }
                            }
                            if (!entries.isEmpty()) userHistory.put(portfolioKey, entries);
                        }
                    } else {
                        int amount = userSection.getInt(portfolioKey);
                        if (amount > 0) {
                            userStocks.put(portfolioKey, amount);
                            StockData existing = stocks.get(portfolioKey.split("#")[0]);
                            userAvgPrices.put(portfolioKey, existing != null ? existing.getCurrentPrice() : 0L);
                        }
                    }
                }
                portfolios.put(uuid, userStocks);
                avgBuyPrices.put(uuid, userAvgPrices);
                purchaseHistory.put(uuid, userHistory);
            }
        }
    }

    public void saveStocks() {
        for (StockData stock : stocks.values()) {
            config.set("stocks." + stock.getName() + ".icon", stock.getIcon());
            config.set("stocks." + stock.getName() + ".slot", stock.getSlot());
            config.set("stocks." + stock.getName() + ".current-price", stock.getCurrentPrice());
            config.set("stocks." + stock.getName() + ".previous-price", stock.getPreviousPrice());
            config.set("stocks." + stock.getName() + ".min-price", stock.getMinPrice());
            config.set("stocks." + stock.getName() + ".max-price", stock.getMaxPrice());
            config.set("stocks." + stock.getName() + ".volatility", stock.getVolatility());
            config.set("stocks." + stock.getName() + ".price-history", stock.getPriceHistory());

            config.set("stocks." + stock.getName() + ".initial-price", stock.getInitialPrice());
            config.set("stocks." + stock.getName() + ".is-leverage", stock.isLeverage());
            config.set("stocks." + stock.getName() + ".consecutive-drops", stock.getConsecutiveDrops());
        }

        config.set("portfolios", null);
        for (Map.Entry<UUID, Map<String, Integer>> entry : portfolios.entrySet()) {
            UUID uuid = entry.getKey();
            Map<String, Long> userAvgPrices = avgBuyPrices.getOrDefault(uuid, Collections.emptyMap());
            Map<String, List<PurchaseEntry>> userHistory = purchaseHistory.getOrDefault(uuid, Collections.emptyMap());
            for (Map.Entry<String, Integer> stockEntry : entry.getValue().entrySet()) {
                String pKey = stockEntry.getKey();
                config.set("portfolios." + uuid + "." + pKey + ".amount", stockEntry.getValue());
                config.set("portfolios." + uuid + "." + pKey + ".avg-price", userAvgPrices.getOrDefault(pKey, 0L));

                List<PurchaseEntry> entries = userHistory.getOrDefault(pKey, Collections.emptyList());
                List<String> rawHistory = new ArrayList<>();
                for (PurchaseEntry e : entries) rawHistory.add(e.price + ":" + e.amount + ":" + e.timestamp);
                config.set("portfolios." + uuid + "." + pKey + ".history", rawHistory);
            }
        }

        String yamlText = config.saveToString();
        Runnable saveAction = () -> {
            try { java.nio.file.Files.writeString(file.toPath(), yamlText); } catch (IOException e) { e.printStackTrace(); }
        };
        if (!plugin.isEnabled()) { saveAction.run(); return; }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, saveAction);
    }

    public void addStock(StockData data) { stocks.put(data.getName(), data); saveStocks(); }

    /**
     * 주식을 삭제합니다. 보유자가 있으면 현재가 기준으로 전량 정산(할인 없음)한 뒤 제거하므로
     * 팔 수 없는 "고아 보유분"이 남지 않습니다. 존재하지 않는 주식이면 false를 반환합니다.
     */
    public boolean removeStock(String stockName) {
        if (!stocks.containsKey(stockName)) return false;

        warnHolders(stockName, "§e[증권 거래소] §f" + stockName + " 주식이 상장폐지되어 현재가로 전량 정산되었습니다.");
        liquidateStock(stockName, false);

        stocks.remove(stockName);
        config.set("stocks." + stockName, null);
        saveStocks();
        return true;
    }

    /** 해당 주식(레버리지 배수 포함)을 1주 이상 보유한 유저 수 */
    public int countHolders(String stockName) {
        int count = 0;
        for (Map<String, Integer> userStocks : portfolios.values()) {
            for (Map.Entry<String, Integer> e : userStocks.entrySet()) {
                String key = e.getKey();
                if ((key.equals(stockName) || key.startsWith(stockName + "#")) && e.getValue() > 0) {
                    count++;
                    break;
                }
            }
        }
        return count;
    }

    /** 잔액이 부족해도 차감합니다 (마이너스 통장 허용). 판매/강제청산 시 빚 정산에 사용합니다. */
    private void forceWithdraw(UUID uuid, long amount) {
        bankManager.setMoney(uuid, bankManager.getMoney(uuid) - amount);
    }

    // ==========================================
    // 🛠 관리자 주식 관리 GUI (/주식 주식설정) - 등록 / 수정 / 삭제
    // ==========================================
    public static final String ADMIN_GUI_TITLE = "§0주식 관리";

    // 주식 등록 시 종류(일반 / 레버리지)를 고르는 27칸 GUI
    public static final String TYPE_SELECT_GUI_TITLE = "§0주식 종류 선택";
    public static final int TYPE_SLOT_NORMAL = 11;
    public static final int TYPE_SLOT_LEVERAGE = 15;
    public static final int TYPE_SLOT_BACK = 22;

    public void openTypeSelectGUI(Player player, int slot, ItemStack icon) {
        Inventory inv = Bukkit.createInventory(null, 27, TYPE_SELECT_GUI_TITLE);

        ItemStack filler = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta fillerMeta = filler.getItemMeta();
        if (fillerMeta != null) {
            fillerMeta.setDisplayName(" ");
            filler.setItemMeta(fillerMeta);
        }
        for (int i = 0; i < 27; i++) inv.setItem(i, filler);

        // 선택한 아이콘과 등록 위치 미리보기
        ItemStack preview = icon.clone();
        preview.setAmount(1);
        ItemMeta previewMeta = preview.getItemMeta();
        if (previewMeta != null) {
            previewMeta.setDisplayName("§f선택한 아이콘");
            previewMeta.setLore(List.of("§7등록 위치: §f" + slot + "번 슬롯"));
            preview.setItemMeta(previewMeta);
        }
        inv.setItem(4, preview);

        ItemStack normal = new ItemStack(Material.EMERALD);
        ItemMeta normalMeta = normal.getItemMeta();
        if (normalMeta != null) {
            normalMeta.setDisplayName("§a§l일반 주식 등록");
            normalMeta.setLore(List.of(
                    "§7가격이 최소가~최대가 범위 안에서 움직이는 기본 주식",
                    "§8§m------------------------",
                    "§f입력 형식:",
                    "§7[주식이름] [현재가] [최소가] [최대가] [등락률]",
                    "§8§m------------------------",
                    "§e클릭하여 선택"));
            normal.setItemMeta(normalMeta);
        }
        inv.setItem(TYPE_SLOT_NORMAL, normal);

        ItemStack leverage = new ItemStack(Material.TNT);
        ItemMeta leverageMeta = leverage.getItemMeta();
        if (leverageMeta != null) {
            leverageMeta.setDisplayName("§c§l레버리지 주식 등록");
            leverageMeta.setLore(List.of(
                    "§72·3·5·10·50배 배수로 거래하는 고위험 주식",
                    "§7가격이 -최대제한 ~ +최대제한 범위에서 움직이며 마이너스도 가능",
                    "§7연속 하락 시 강제청산·초기화가 발생합니다",
                    "§8§m------------------------",
                    "§f입력 형식:",
                    "§7[주식이름] [초기금액] [등락률] [최대제한]",
                    "§8§m------------------------",
                    "§e클릭하여 선택"));
            leverage.setItemMeta(leverageMeta);
        }
        inv.setItem(TYPE_SLOT_LEVERAGE, leverage);

        ItemStack back = new ItemStack(Material.BARRIER);
        ItemMeta backMeta = back.getItemMeta();
        if (backMeta != null) {
            backMeta.setDisplayName("§7뒤로가기");
            backMeta.setLore(List.of("§8주식 관리 화면으로 돌아갑니다"));
            back.setItemMeta(backMeta);
        }
        inv.setItem(TYPE_SLOT_BACK, back);

        player.openInventory(inv);
    }

    public void openAdminGUI(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, ADMIN_GUI_TITLE);

        // 빈 칸: 거래소 GUI의 해당 위치에 새 주식을 등록할 수 있는 자리
        ItemStack empty = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta emptyMeta = empty.getItemMeta();
        if (emptyMeta != null) {
            emptyMeta.setDisplayName("§a[빈 칸] 주식 등록");
            emptyMeta.setLore(List.of(
                    "§7내 인벤토리에서 주식 아이콘으로 쓸 아이템을",
                    "§7마우스로 집은 상태로 이 칸을 클릭하세요.",
                    "§8§m------------------------",
                    "§e클릭 §f: 주식 등록 §7(일반 / 레버리지 선택)"));
            empty.setItemMeta(emptyMeta);
        }
        for (int i = 0; i < 54; i++) inv.setItem(i, empty);

        // 등록된 주식: 자기 슬롯 위치에 정보와 함께 표시
        for (StockData stock : stocks.values()) {
            ItemStack icon = stock.getIcon().clone();
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                meta.setDisplayName("§e§l" + stock.getName());
                List<String> lore = new ArrayList<>();
                lore.add("§8§m------------------------");
                lore.add("§f타입: " + (stock.isLeverage() ? "§c레버리지" : "§a일반"));
                lore.add("§f현재가: §e" + String.format("%,d", stock.getCurrentPrice()) + "원");
                lore.add("§f초기가: §7" + String.format("%,d", stock.getInitialPrice()) + "원");
                lore.add("§f등락률: §7" + stock.getVolatility());
                if (stock.isLeverage()) {
                    lore.add("§f가격 제한: §7±" + String.format("%,d", stock.getMaxPrice()) + "원");
                } else {
                    lore.add("§f가격 범위: §7" + String.format("%,d", stock.getMinPrice()) + " ~ " + String.format("%,d", stock.getMaxPrice()) + "원");
                }
                lore.add("§f보유자: §7" + countHolders(stock.getName()) + "명");
                lore.add("§8§m------------------------");
                lore.add("§e좌클릭 §f: 등락률/가격제한 수정");
                lore.add("§c쉬프트+우클릭 §f: 삭제 §7(보유자는 현재가로 정산)");
                meta.setLore(lore);
                icon.setItemMeta(meta);
            }
            inv.setItem(stock.getSlot(), icon);
        }
        player.openInventory(inv);
    }

    public void shutdown() {
        saveStocks();
        if (stockTask != null && !stockTask.isCancelled()) stockTask.cancel();
        stocks.clear(); portfolios.clear(); avgBuyPrices.clear(); purchaseHistory.clear();
        for (Player p : Bukkit.getOnlinePlayers()) {
            String t = p.getOpenInventory().getTitle();
            if (t.equals("§0증권 거래소") || t.equals("§0주식 등록 및 관리") || t.equals("§0레버리지 주식 등록") || t.startsWith("§0레버리지: ")) {
                p.closeInventory();
            }
        }
    }

    public void startTask() {
        if (stockTask != null && !stockTask.isCancelled()) stockTask.cancel();
        updateIntervalSeconds = 600; secondsUntilUpdate = updateIntervalSeconds;
        stockTask = new StockTask(this).runTaskTimer(plugin, 20L, 20L);
    }

    public void tickCountdown() {
        if (!isMarketOpen) return;
        announceCountdown(secondsUntilUpdate);
        secondsUntilUpdate--;
        if (secondsUntilUpdate <= 0) {
            fluctuateAll();
            Bukkit.broadcastMessage("§b[증권 거래소] §f주식 시세가 갱신되었습니다!");
        }
    }

    private void announceCountdown(int remainingSeconds) {
        String message = null;
        switch (remainingSeconds) {
            case 600 -> message = "§b[증권 거래소] §f주식 변경까지 §e10분§f 남았습니다.";
            case 300 -> message = "§b[증권 거래소] §f주식 변경까지 §e5분§f 남았습니다.";
            case 60 -> message = "§b[증권 거래소] §f주식 변경까지 §e1분§f 남았습니다.";
            case 3, 2, 1 -> message = "§b[증권 거래소] §f주식 변경까지 §e" + remainingSeconds + "초§f 남았습니다.";
        }
        if (message != null) Bukkit.broadcastMessage(message);
    }

    public int getOwnedStock(UUID uuid, String portfolioKey) {
        return portfolios.getOrDefault(uuid, new HashMap<>()).getOrDefault(portfolioKey, 0);
    }

    public void setOwnedStock(UUID uuid, String portfolioKey, int amount) {
        Map<String, Integer> userStocks = portfolios.computeIfAbsent(uuid, k -> new HashMap<>());
        if (amount <= 0) userStocks.remove(portfolioKey);
        else userStocks.put(portfolioKey, amount);
    }

    /**
     * 해당 종목의 총 보유 수량을 반환합니다.
     * 레버리지 주식은 배수별 키(종목명#배수)로 나뉘어 저장되므로 모든 배수의 보유량을 합산합니다.
     */
    public int getTotalOwnedStock(UUID uuid, String stockName) {
        Map<String, Integer> userStocks = portfolios.get(uuid);
        if (userStocks == null) return 0;

        int total = 0;
        for (Map.Entry<String, Integer> e : userStocks.entrySet()) {
            String key = e.getKey();
            if (key.equals(stockName) || key.startsWith(stockName + "#")) total += e.getValue();
        }
        return total;
    }

    public long getAvgBuyPrice(UUID uuid, String portfolioKey) {
        return avgBuyPrices.getOrDefault(uuid, Collections.emptyMap()).getOrDefault(portfolioKey, 0L);
    }
    private void setAvgBuyPrice(UUID uuid, String portfolioKey, long avgPrice) {
        avgBuyPrices.computeIfAbsent(uuid, k -> new HashMap<>()).put(portfolioKey, avgPrice);
    }
    private void clearAvgBuyPrice(UUID uuid, String portfolioKey) {
        if (avgBuyPrices.containsKey(uuid)) avgBuyPrices.get(uuid).remove(portfolioKey);
    }

    public List<PurchaseEntry> getPurchaseHistory(UUID uuid, String portfolioKey) {
        return purchaseHistory.getOrDefault(uuid, Collections.emptyMap()).getOrDefault(portfolioKey, Collections.emptyList());
    }
    private void addPurchaseRecord(UUID uuid, String portfolioKey, long price, int amount) {
        List<PurchaseEntry> list = purchaseHistory.computeIfAbsent(uuid, k -> new HashMap<>()).computeIfAbsent(portfolioKey, k -> new ArrayList<>());
        list.add(0, new PurchaseEntry(price, amount, System.currentTimeMillis()));
        while (list.size() > PURCHASE_HISTORY_SIZE) list.remove(list.size() - 1);
    }
    private void clearPurchaseHistory(UUID uuid, String portfolioKey) {
        if (purchaseHistory.containsKey(uuid)) purchaseHistory.get(uuid).remove(portfolioKey);
    }

    // 💡 레버리지 및 일반 주식 통합 구매 로직
    public void buyStock(Player player, String stockName, int leverage, boolean max) {
        StockData stock = stocks.get(stockName);
        if (stock == null) return;

        long price = stock.getCurrentPrice();
        if (price <= 0) {
            player.sendMessage("§c해당 주식은 현재 가치가 마이너스(위험 상태)이므로 신규 매수가 불가능합니다.");
            return;
        }

        long balance = bankManager.getMoney(player.getUniqueId());
        String pKey = leverage > 1 ? stockName + "#" + leverage : stockName;

        int owned = getOwnedStock(player.getUniqueId(), pKey);
        // 💡 수정됨: 보유 한도는 배수별이 아니라 종목 단위 - 레버리지 주식은 모든 배수의 보유량을 합산해서 제한
        int totalOwned = getTotalOwnedStock(player.getUniqueId(), stockName);
        int remainingCapacity = MAX_HOLDING_PER_STOCK - totalOwned;
        if (remainingCapacity <= 0) {
            player.sendMessage("§c해당 종목의 최대 보유 수량(" + MAX_HOLDING_PER_STOCK + "주" + (stock.isLeverage() ? ", 모든 배수 합산" : "") + ")에 도달했습니다.");
            return;
        }

        if (balance < price) { player.sendMessage("§c돈이 부족합니다."); return; }

        int amountToBuy = 1;
        if (max) {
            amountToBuy = (int) Math.min(balance / price, remainingCapacity);
            if (amountToBuy > 50) amountToBuy = 50;
        }

        if (amountToBuy <= 0) return;

        long totalCost = price * amountToBuy;
        bankManager.withdraw(player.getUniqueId(), totalCost);
        setOwnedStock(player.getUniqueId(), pKey, owned + amountToBuy);

        long oldAvg = getAvgBuyPrice(player.getUniqueId(), pKey);
        long newAvg = owned <= 0 ? price : Math.round(((double) oldAvg * owned + (double) price * amountToBuy) / (owned + amountToBuy));
        setAvgBuyPrice(player.getUniqueId(), pKey, newAvg);
        addPurchaseRecord(player.getUniqueId(), pKey, price, amountToBuy);

        String levStr = leverage > 1 ? " (" + leverage + "배수)" : "";
        player.sendMessage("§a" + stockName + levStr + " 주식을 " + amountToBuy + "주 매수했습니다. (-" + String.format("%,d", totalCost) + "원)");

        if (stock.isLeverage()) openLeverageGUI(player, stockName);
        else openStockGUI(player);
    }

    // 💡 레버리지 배수를 적용한 정산 판매 로직
    public void sellStock(Player player, String stockName, int leverage, boolean all) {
        StockData stock = stocks.get(stockName);
        if (stock == null) return;

        String pKey = leverage > 1 ? stockName + "#" + leverage : stockName;
        int owned = getOwnedStock(player.getUniqueId(), pKey);
        if (owned <= 0) {
            player.sendMessage("§c해당 배수의 보유 주식이 없습니다.");
            return;
        }

        int amountToSell = all ? Math.min(owned, 50) : 1;
        long avgPrice = getAvgBuyPrice(player.getUniqueId(), pKey);

        // 💸 수익 계산: 원금 + {(현재가 - 평단가) * 배수 * 수량}
        long principal = avgPrice * amountToSell;
        long profitLoss = (stock.getCurrentPrice() - avgPrice) * leverage * amountToSell;
        long totalEarned = principal + profitLoss;

        if (totalEarned >= 0) {
            bankManager.addMoney(player.getUniqueId(), totalEarned);
            player.sendMessage("§c" + stockName + (leverage > 1 ? "(" + leverage + "배)" : "") + " 주식을 " + amountToSell + "주 매도했습니다. (+" + String.format("%,d", totalEarned) + "원)");
        } else {
            long penaltyAmount = Math.abs(totalEarned);
            // 💡 수정됨: 통장 잔액이 부족해도 처분 가능 (마이너스 통장 허용)
            long balanceBefore = bankManager.getMoney(player.getUniqueId());
            forceWithdraw(player.getUniqueId(), penaltyAmount);
            player.sendMessage("§c" + stockName + " 악성 주식을 처분했습니다. (-" + String.format("%,d", penaltyAmount) + "원 차감)");
            if (balanceBefore < penaltyAmount) {
                player.sendMessage("§4[!] §c통장 잔액이 부족해 §f" + String.format("%,d", balanceBefore - penaltyAmount) + "원§c(마이너스)이 되었습니다.");
            }
        }

        int remainingStock = owned - amountToSell;
        setOwnedStock(player.getUniqueId(), pKey, remainingStock);
        if (remainingStock == 0) {
            clearAvgBuyPrice(player.getUniqueId(), pKey);
            clearPurchaseHistory(player.getUniqueId(), pKey);
        }

        if (stock.isLeverage()) openLeverageGUI(player, stockName);
        else openStockGUI(player);
    }

    public void openStockGUI(Player player) {
        Inventory inv = Bukkit.createInventory(null, 54, "§0증권 거래소");

        for (StockData stock : stocks.values()) {
            ItemStack item = stock.getIcon().clone();
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName("§e§l" + stock.getName());
                List<String> lore = new ArrayList<>();
                long current = stock.getCurrentPrice();
                long prev = stock.getPreviousPrice();
                String trend = current > prev ? "§c▲ (상승)" : current < prev ? "§9▼ (하락)" : "§7- (동결)";

                lore.add("§8§m------------------------");
                lore.add("§f현재가: §e" + String.format("%,d", current) + "원 " + trend);
                lore.add("§f전일가: §7" + String.format("%,d", prev) + "원");

                if (stock.getConsecutiveDrops() > 0) {
                    lore.add("§c하락 스택: " + stock.getConsecutiveDrops() + "연속 하락 중...");
                }

                lore.add("§8§m------------------------");

                if (stock.isLeverage()) {
                    int totalOwned = 0;
                    for (int lev : new int[]{2, 3, 5, 10, 50}) totalOwned += getOwnedStock(player.getUniqueId(), stock.getName() + "#" + lev);
                    lore.add("§f내 총 보유량: §a" + totalOwned + "주");
                    lore.add("§8§m------------------------");
                    lore.add("§e▶ 좌/우클릭하여 레버리지 거래소 열기");
                } else {
                    int ownedAmount = getOwnedStock(player.getUniqueId(), stock.getName());
                    lore.add("§f내 보유량: §a" + ownedAmount + "주");
                    if (ownedAmount > 0) {
                        long avgBuy = getAvgBuyPrice(player.getUniqueId(), stock.getName());
                        long profitPerShare = current - avgBuy;
                        String profitColor = profitPerShare > 0 ? "§c▲" : profitPerShare < 0 ? "§9▼" : "§7-";
                        lore.add("§f내 평균 매수가: §e" + String.format("%,d", avgBuy) + "원 §7(" + profitColor + " " + String.format("%,d", Math.abs(profitPerShare)) + "원/주)");
                    }
                    lore.add("§8§m------------------------");
                    lore.add("§d우클릭 §f: 1주 구매 / §d쉬프트+우클릭 §f: 최대 구매 (최대 50주)");
                    lore.add("§b좌클릭 §f: 1주 판매 / §b쉬프트+좌클릭 §f: 최대 판매 (최대 50주)");
                }
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(stock.getSlot(), item);
        }
        player.openInventory(inv);
    }

    // 💡 레버리지 전용 거래 GUI (27칸)
    public void openLeverageGUI(Player player, String stockName) {
        StockData stock = stocks.get(stockName);
        if (stock == null) return;

        Inventory inv = Bukkit.createInventory(null, 27, "§0레버리지: " + stockName);
        int[] multipliers = {2, 3, 5, 10, 50};
        int[] slots = {11, 12, 13, 14, 15};

        for (int i = 0; i < 5; i++) {
            int lev = multipliers[i];
            ItemStack item = stock.getIcon().clone();
            ItemMeta meta = item.getItemMeta();
            meta.setDisplayName("§c§l" + lev + "배 레버리지");

            String pKey = stockName + "#" + lev;
            int owned = getOwnedStock(player.getUniqueId(), pKey);
            long avgPrice = getAvgBuyPrice(player.getUniqueId(), pKey);

            List<String> lore = new ArrayList<>();
            lore.add("§8현재 주가: " + String.format("%,d", stock.getCurrentPrice()) + "원");
            lore.add("§f내 보유량: §a" + owned + "주");

            if (owned > 0) {
                lore.add("§f내 평단가: §e" + String.format("%,d", avgPrice) + "원");
                long profitLoss = (stock.getCurrentPrice() - avgPrice) * lev;
                String color = profitLoss > 0 ? "§c+" : (profitLoss < 0 ? "§9" : "§7");
                lore.add("§f1주당 손익: " + color + String.format("%,d", profitLoss) + "원");
            }
            lore.add("§8§m------------------------");
            lore.add("§d좌클릭: 1주 구매 / 쉬프트+좌클릭: 최대 구매 (최대 50주)");
            lore.add("§b우클릭: 1주 판매 / 쉬프트+우클릭: 최대 판매 (최대 50주)");

            meta.setLore(lore);
            item.setItemMeta(meta);
            inv.setItem(slots[i], item);
        }
        player.openInventory(inv);
    }

    public void fluctuateAll() {
        boolean changed = false;
        Random random = new Random();

        for (StockData stock : stocks.values()) {
            double swing = (random.nextDouble() * 2 - 1) * stock.getVolatility();
            // 💡 수정됨: 절댓값 기준으로 폭을 계산 - 현재가가 마이너스여도 swing 부호 그대로 상승/하락이 적용됨
            long changeAmount = Math.round(Math.abs(stock.getCurrentPrice()) * swing);
            if (changeAmount == 0) changeAmount = random.nextBoolean() ? 1 : -1;
            long newPrice = stock.getCurrentPrice() + changeAmount;

            stock.updatePrice(newPrice);
            changed = true;

            int drops = stock.getConsecutiveDrops();
            boolean needReset = false;

            // 💡 타임라인에 따른 강제 청산 / 초기화 로직 (3의 배수: 3·6연속=강제청산, 9연속=초기화)
            if (stock.isLeverage()) {
                if (drops == 2) {
                    warnHolders(stock.getName(), "§e⚠️ [경고] 다음 갱신 때 한 번 더 하락하면 " + stock.getName() + " 주식이 강제 청산됩니다!");
                } else if (drops == 3) {
                    warnHolders(stock.getName(), "§c💥 [청산] 3연속 하락! 보유 중인 " + stock.getName() + " 레버리지 주식이 자비 없이 강제 청산되었습니다.");
                    liquidateStock(stock.getName(), false); // 100% 반영
                } else if (drops == 5) {
                    // 💡 추가됨: 6연속(2차 강제청산) 전 사전 경고
                    warnHolders(stock.getName(), "§e⚠️ [경고] 다음 갱신 때 한 번 더 하락하면 " + stock.getName() + " 주식이 강제 청산됩니다!");
                } else if (drops == 6) {
                    // 💡 추가됨: 3연속 이후 다시 매수한 물량 대상 2차 강제청산
                    warnHolders(stock.getName(), "§c💥 [청산] 6연속 하락! 보유 중인 " + stock.getName() + " 레버리지 주식이 자비 없이 강제 청산되었습니다.");
                    liquidateStock(stock.getName(), false); // 100% 반영
                } else if (drops == 8) {
                    // 💡 추가됨: 9연속(초기화) 전 사전 경고
                    warnHolders(stock.getName(), "§e⚠️ [경고] 다음 갱신 때 한 번 더 하락하면 " + stock.getName() + " 주식이 강제 초기화됩니다!");
                } else if (drops == 9) {
                    warnHolders(stock.getName(), "§b🔄 [초기화] 9연속 하락! " + stock.getName() + " 주식이 강제 처분(50% 탕감 적용) 후 초기 금액으로 부활합니다.");
                    liquidateStock(stock.getName(), true); // 50% 반환/탕감
                    needReset = true;
                }
            } else {
                if (drops == 4) {
                    // 💡 추가됨: 레버리지의 2연속(청산 전 경고)과 동일하게, 일반 주식도 초기화 1회차 전에 사전 경고
                    warnHolders(stock.getName(), "§e⚠️ [경고] 다음 갱신 때 한 번 더 하락하면 " + stock.getName() + " 주식이 강제 초기화됩니다!");
                } else if (drops == 5) {
                    warnHolders(stock.getName(), "§b🔄 [초기화] 5연속 하락! " + stock.getName() + " 주식이 강제 처분(50% 탕감 적용) 후 초기 금액으로 부활합니다.");
                    liquidateStock(stock.getName(), true); // 50% 반환/탕감
                    needReset = true;
                }
            }

            if (needReset) {
                stock.resetToInitial();
            }
        }

        secondsUntilUpdate = updateIntervalSeconds;
        if (changed) {
            saveStocks();
            Bukkit.getOnlinePlayers().forEach(p -> {
                String title = p.getOpenInventory().getTitle();
                if (title.equals("§0증권 거래소")) openStockGUI(p);
                else if (title.startsWith("§0레버리지: ")) {
                    String sName = title.replace("§0레버리지: ", "").trim();
                    openLeverageGUI(p, sName);
                }
            });
        }
    }

    // 💡 특정 주식 보유자 전체에게 강제 매도(청산)를 집행하는 시스템
    private void liquidateStock(String stockName, boolean applyHalfDiscount) {
        StockData stock = stocks.get(stockName);
        for (UUID uuid : portfolios.keySet()) {
            Map<String, Integer> userStocks = portfolios.get(uuid);
            List<String> toRemove = new ArrayList<>();

            for (String key : userStocks.keySet()) {
                if (key.equals(stockName) || key.startsWith(stockName + "#")) {
                    int amount = userStocks.get(key);
                    long avgPrice = getAvgBuyPrice(uuid, key);

                    int leverage = 1;
                    if (key.contains("#")) leverage = Integer.parseInt(key.split("#")[1]);

                    long principal = avgPrice * amount;
                    long profitLoss = (stock.getCurrentPrice() - avgPrice) * leverage * amount;
                    long totalReturn = principal + profitLoss;

                    if (applyHalfDiscount) totalReturn /= 2;

                    if (totalReturn >= 0) {
                        bankManager.addMoney(uuid, totalReturn);
                    } else {
                        // 빚 청산의 경우 잔고를 무시하고 차감합니다 (마이너스 통장 허용)
                        forceWithdraw(uuid, Math.abs(totalReturn));
                    }
                    toRemove.add(key);
                }
            }

            for (String key : toRemove) {
                userStocks.remove(key);
                clearAvgBuyPrice(uuid, key);
                clearPurchaseHistory(uuid, key);
            }
        }
    }

    // 특정 주식을 보유한 유저들에게만 메시지를 보내는 함수
    private void warnHolders(String stockName, String message) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            Map<String, Integer> userStocks = portfolios.get(p.getUniqueId());
            if (userStocks != null) {
                for (String key : userStocks.keySet()) {
                    if ((key.equals(stockName) || key.startsWith(stockName + "#")) && userStocks.get(key) > 0) {
                        p.sendMessage(message);
                        break;
                    }
                }
            }
        }
    }

    public Map<String, StockData> getStocks() { return stocks; }
}