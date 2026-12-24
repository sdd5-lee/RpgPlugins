package org.farmPlugin.bankSystem.stock;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class StockGUIListener implements Listener {
    private final StockManager stockManager;

    public static class PendingStock {
        public int slot;
        public ItemStack icon;
        public boolean isLeverage;
        public PendingStock(int slot, ItemStack icon, boolean isLeverage) { 
            this.slot = slot; this.icon = icon; this.isLeverage = isLeverage; 
        }
    }
    // 채팅 입력은 비동기 스레드에서 읽히므로 동시성 맵 사용
    private final Map<UUID, PendingStock> pendingRegistrations = new ConcurrentHashMap<>();
    // 수정 중인 플레이어 -> 수정 대상 주식 이름
    private final Map<UUID, String> pendingEdits = new ConcurrentHashMap<>();

    // 종류(일반/레버리지) 선택 GUI를 보고 있는 플레이어 -> 선택한 슬롯과 아이콘
    // (GUI가 바뀌면 마우스로 들고 있던 아이템이 인벤토리로 돌아가므로, 클릭 시점에 미리 복사해 보관)
    public static class PendingSelection {
        public final int slot;
        public final ItemStack icon;
        public PendingSelection(int slot, ItemStack icon) { this.slot = slot; this.icon = icon; }
    }
    private final Map<UUID, PendingSelection> pendingSelections = new ConcurrentHashMap<>();

    public StockGUIListener(StockManager stockManager) {
        this.stockManager = stockManager;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();

        if (title.equals("§0증권 거래소")) {
            event.setCancelled(true);
            if (!stockManager.isMarketOpen()) {
                player.sendMessage("§c현재 장이 마감되어 거래할 수 없습니다.");
                player.closeInventory();
                return;
            }

            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || !clicked.hasItemMeta()) return;

            String stockName = ChatColor.stripColor(clicked.getItemMeta().getDisplayName());
            StockData stockData = stockManager.getStocks().get(stockName);
            
            // 💡 레버리지 주식 클릭 시 27칸 배수 선택 GUI로 이동
            if (stockData != null && stockData.isLeverage()) {
                stockManager.openLeverageGUI(player, stockName);
                return;
            }

            if (event.isRightClick()) {
                stockManager.buyStock(player, stockName, 1, event.isShiftClick());
            } else if (event.isLeftClick()) {
                stockManager.sellStock(player, stockName, 1, event.isShiftClick());
            }
        }
        
        // 💡 27칸 레버리지 전용 거래소
        else if (title.startsWith("§0레버리지: ")) {
            event.setCancelled(true);
            if (!stockManager.isMarketOpen()) {
                player.sendMessage("§c현재 장이 마감되어 거래할 수 없습니다.");
                player.closeInventory();
                return;
            }
            
            String stockName = title.replace("§0레버리지: ", "").trim();
            ItemStack clicked = event.getCurrentItem();
            if (clicked == null || !clicked.hasItemMeta()) return;
            
            String disp = ChatColor.stripColor(clicked.getItemMeta().getDisplayName());
            int leverage = 1;
            if (disp.contains("2배")) leverage = 2;
            else if (disp.contains("3배")) leverage = 3;
            else if (disp.contains("5배")) leverage = 5;
            else if (disp.contains("10배")) leverage = 10;
            else if (disp.contains("50배")) leverage = 50;
            else return;

            if (event.isLeftClick()) { 
                stockManager.buyStock(player, stockName, leverage, event.isShiftClick());
            } else if (event.isRightClick()) { 
                stockManager.sellStock(player, stockName, leverage, event.isShiftClick());
            }
        }

        // 🛠 관리자 주식 관리 GUI (등록 / 수정 / 삭제)
        else if (title.equals(StockManager.ADMIN_GUI_TITLE)) {
            handleAdminClick(event, player);
        }

        // 🔀 주식 종류 선택 GUI (일반 / 레버리지)
        else if (title.equals(StockManager.TYPE_SELECT_GUI_TITLE)) {
            handleTypeSelectClick(event, player);
        }
    }

    private void handleAdminClick(InventoryClickEvent event, Player player) {
        // 아래(내 인벤토리) 클릭: 아이템을 마우스로 집는 것은 허용하되, 위 GUI로 아이템이 넘어가는 동작은 차단
        if (event.getRawSlot() >= 54) {
            if (event.isShiftClick() || event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
                event.setCancelled(true);
            }
            return;
        }

        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0) return;

        // 클릭한 칸에 등록된 주식이 있는지 슬롯 번호로 확인 (아이콘이 유리판이어도 구분 가능)
        StockData stock = null;
        for (StockData s : stockManager.getStocks().values()) {
            if (s.getSlot() == slot) { stock = s; break; }
        }

        // ① 빈 칸 -> 주식 등록 (아이콘을 집은 채로 클릭 -> 일반/레버리지 종류 선택 GUI)
        if (stock == null) {
            if (!event.isLeftClick() && !event.isRightClick()) return;

            ItemStack cursor = event.getCursor();
            if (cursor == null || cursor.getType() == Material.AIR) {
                player.sendMessage("§c아래 인벤토리에서 주식 아이콘으로 쓸 아이템을 마우스로 집은 상태로 빈 칸을 클릭하세요!");
                return;
            }

            // GUI가 바뀌면 커서의 아이템이 인벤토리로 돌아가므로 지금 아이콘을 복사해 보관
            ItemStack icon = cursor.clone();
            icon.setAmount(1);
            pendingSelections.put(player.getUniqueId(), new PendingSelection(slot, icon));
            Bukkit.getScheduler().runTask(stockManager.getPlugin(), () -> stockManager.openTypeSelectGUI(player, slot, icon));
            return;
        }

        // ② 쉬프트+우클릭 -> 삭제
        if (event.isShiftClick() && event.isRightClick()) {
            String name = stock.getName();
            if (stockManager.removeStock(name)) {
                player.sendMessage("§c주식 [" + name + "] 을(를) 삭제했습니다. §7(보유자는 현재가로 정산되었습니다)");
            } else {
                player.sendMessage("§c이미 삭제되었거나 존재하지 않는 주식입니다.");
            }
            stockManager.openAdminGUI(player);
            return;
        }

        // ③ 좌클릭 -> 수정
        if (event.isLeftClick() && !event.isShiftClick()) {
            pendingEdits.put(player.getUniqueId(), stock.getName());
            player.closeInventory();
            player.sendMessage("§8=================================");
            player.sendMessage("§e[주식 수정] §f" + stock.getName());
            player.sendMessage("§a채팅으로 아래 형식에 맞춰 입력해주세요. §7(종료하시려면 '취소' 입력)");
            if (stock.isLeverage()) {
                player.sendMessage("§b형식: §f[등락률] [최대제한]");
                player.sendMessage("§7현재: 등락률 " + stock.getVolatility() + " / 제한 ±" + String.format("%,d", stock.getMaxPrice()) + "원");
            } else {
                player.sendMessage("§b형식: §f[등락률] [최소가] [최대가]");
                player.sendMessage("§7현재: 등락률 " + stock.getVolatility() + " / 범위 " + String.format("%,d", stock.getMinPrice()) + " ~ " + String.format("%,d", stock.getMaxPrice()) + "원");
            }
            player.sendMessage("§8=================================");
        }
    }

    private void handleTypeSelectClick(InventoryClickEvent event, Player player) {
        event.setCancelled(true);
        UUID uuid = player.getUniqueId();

        PendingSelection sel = pendingSelections.get(uuid);
        if (sel == null) { player.closeInventory(); return; }

        int clicked = event.getRawSlot();
        if (clicked < 0 || clicked >= 27) return; // 아래 인벤토리 / 창 밖 클릭 무시

        if (clicked == StockManager.TYPE_SLOT_BACK) {
            pendingSelections.remove(uuid);
            stockManager.openAdminGUI(player);
            return;
        }

        boolean isLeverage;
        if (clicked == StockManager.TYPE_SLOT_NORMAL) isLeverage = false;
        else if (clicked == StockManager.TYPE_SLOT_LEVERAGE) isLeverage = true;
        else return;

        pendingSelections.remove(uuid);
        pendingRegistrations.put(uuid, new PendingStock(sel.slot, sel.icon, isLeverage));
        player.closeInventory();
        sendRegisterPrompt(player, sel.slot, isLeverage);
    }

    private void sendRegisterPrompt(Player player, int slot, boolean isLeverage) {
        player.sendMessage("§8=================================");
        player.sendMessage("§e[" + (isLeverage ? "레버리지 " : "") + "주식 등록] §f해당 아이템을 " + slot + "번 슬롯에 등록합니다.");
        player.sendMessage("§a채팅으로 아래 형식에 맞춰 입력해주세요. §7('취소' 입력 시 관리 화면으로 돌아갑니다)");
        if (isLeverage) {
            player.sendMessage("§b형식: §f[주식이름] [초기금액] [등락률] [최대제한]");
            player.sendMessage("§7예시: 다이아전자 5000 0.15 1000000 §8(가격이 -100만~+100만 사이로 제한됨)");
        } else {
            player.sendMessage("§b형식: §f[주식이름] [현재가] [최소가] [최대가] [등락률]");
            player.sendMessage("§7예시: 다이아전자 5000 1000 50000 0.15");
        }
        player.sendMessage("§8=================================");
    }

    // 종류 선택 GUI를 ESC 등으로 그냥 닫으면 보관해둔 선택 정보 정리
    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;
        if (event.getView().getTitle().equals(StockManager.TYPE_SELECT_GUI_TITLE)) {
            pendingSelections.remove(player.getUniqueId());
        }
    }

    // 관리자 GUI 위쪽 칸으로 아이템을 드래그해서 넣는 동작 차단
    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        String dragTitle = event.getView().getTitle();
        if (dragTitle.equals(StockManager.TYPE_SELECT_GUI_TITLE)) { event.setCancelled(true); return; }
        if (!dragTitle.equals(StockManager.ADMIN_GUI_TITLE)) return;
        for (int raw : event.getRawSlots()) {
            if (raw < 54) { event.setCancelled(true); return; }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();

        // ✏️ 주식 수정 입력 대기 중
        String editingName = pendingEdits.get(uuid);
        if (editingName != null) {
            event.setCancelled(true);
            String editMsg = event.getMessage().trim();
            if (editMsg.equals("취소")) {
                pendingEdits.remove(uuid);
                player.sendMessage("§c주식 수정이 취소되었습니다.");
                Bukkit.getScheduler().runTask(stockManager.getPlugin(), () -> stockManager.openAdminGUI(player));
                return;
            }
            String[] editArgs = editMsg.split("\\s+");
            Bukkit.getScheduler().runTask(stockManager.getPlugin(), () -> applyEdit(player, editingName, editArgs));
            return;
        }

        // ➕ 주식 등록 입력 대기 중
        PendingStock pending = pendingRegistrations.get(uuid);
        if (pending == null) return;

        event.setCancelled(true);
        String msg = event.getMessage().trim();
        if (msg.equals("취소")) {
            pendingRegistrations.remove(uuid);
            player.sendMessage("§c주식 등록이 취소되었습니다.");
            Bukkit.getScheduler().runTask(stockManager.getPlugin(), () -> stockManager.openAdminGUI(player));
            return;
        }

        String[] args = msg.split("\\s+");
        Bukkit.getScheduler().runTask(stockManager.getPlugin(), () -> {
            try {
                StockData newStock;
                if (pending.isLeverage) {
                    if (args.length != 4) {
                        player.sendMessage("§c입력 형식이 잘못되었습니다! (예: 다이아 5000 0.15 1000000)");
                        return;
                    }
                    String name = args[0];
                    if (!name.startsWith("[레버리지]")) name = "[레버리지] " + name;
                    long initial = Long.parseLong(args[1]);
                    double vol = Double.parseDouble(args[2]);
                    // 💡 관리자가 입력한 [최대제한] 값을 ± 대칭으로 적용해 상하한 폭주를 방지
                    long limit = Math.abs(Long.parseLong(args[3]));

                    if (limit == 0) {
                        player.sendMessage("§c최대제한 값은 0보다 커야 합니다!");
                        return;
                    }
                    if (initial > limit) {
                        player.sendMessage("§c초기금액이 최대제한(§f" + String.format("%,d", limit) + "원§c)보다 큽니다! 최대제한을 더 크게 입력해주세요.");
                        return;
                    }

                    newStock = new StockData(name, pending.icon, pending.slot, initial, initial, -limit, limit, vol, initial, true);
                } else {
                    if (args.length != 5) {
                        player.sendMessage("§c입력 형식이 잘못되었습니다! (예: 다이아 5000 100 50000 0.15)");
                        return;
                    }
                    String name = args[0];
                    long current = Long.parseLong(args[1]);
                    long min = Long.parseLong(args[2]);
                    long max = Long.parseLong(args[3]);
                    double vol = Double.parseDouble(args[4]);
                    
                    newStock = new StockData(name, pending.icon, pending.slot, current, current, min, max, vol, current, false);
                }

                // 같은 이름으로 등록하면 기존 주식이 덮어써지고, '.'은 stock.yml 경로를 깨뜨리므로 사전 차단
                if (stockManager.getStocks().containsKey(newStock.getName())) {
                    player.sendMessage("§c이미 같은 이름의 주식이 있습니다! 다른 이름으로 다시 입력해주세요.");
                    return;
                }
                if (newStock.getName().contains(".")) {
                    player.sendMessage("§c주식 이름에는 '.'을 사용할 수 없습니다! 다시 입력해주세요.");
                    return;
                }
                
                for (StockData existing : stockManager.getStocks().values()) {
                    if (existing.getSlot() == pending.slot) {
                        pendingRegistrations.remove(uuid);
                        player.sendMessage("§c해당 슬롯에 이미 다른 주식이 등록되어 있어 등록을 중단했습니다.");
                        stockManager.openAdminGUI(player);
                        return;
                    }
                }

                stockManager.addStock(newStock);
                pendingRegistrations.remove(uuid);
                player.sendMessage("§a성공적으로 시스템에 등록되었습니다!");
                stockManager.openAdminGUI(player);

            } catch (NumberFormatException e) {
                player.sendMessage("§c가격이나 등락률에는 숫자만 입력해주세요!");
            }
        });
    }

    // ✏️ 수정 입력 처리 (메인 스레드에서 실행)
    private void applyEdit(Player player, String stockName, String[] args) {
        UUID uuid = player.getUniqueId();
        StockData stock = stockManager.getStocks().get(stockName);
        if (stock == null) {
            pendingEdits.remove(uuid);
            player.sendMessage("§c수정하려던 주식이 이미 삭제되었습니다.");
            stockManager.openAdminGUI(player);
            return;
        }

        try {
            if (stock.isLeverage()) {
                if (args.length != 2) {
                    player.sendMessage("§c입력 형식이 잘못되었습니다! (예: 0.15 1000000)");
                    return;
                }
                double vol = Double.parseDouble(args[0]);
                long limit = Math.abs(Long.parseLong(args[1]));
                if (limit == 0) {
                    player.sendMessage("§c최대제한 값은 0보다 커야 합니다!");
                    return;
                }
                if (stock.getInitialPrice() > limit) {
                    player.sendMessage("§c초기가(§f" + String.format("%,d", stock.getInitialPrice()) + "원§c)보다 작은 제한은 설정할 수 없습니다!");
                    return;
                }
                stock.setVolatility(vol);
                stock.setLimits(-limit, limit);
            } else {
                if (args.length != 3) {
                    player.sendMessage("§c입력 형식이 잘못되었습니다! (예: 0.15 1000 50000)");
                    return;
                }
                double vol = Double.parseDouble(args[0]);
                long min = Long.parseLong(args[1]);
                long max = Long.parseLong(args[2]);
                if (min >= max) {
                    player.sendMessage("§c최소가는 최대가보다 작아야 합니다!");
                    return;
                }
                stock.setVolatility(vol);
                stock.setLimits(min, max);
            }
        } catch (NumberFormatException e) {
            player.sendMessage("§c등락률과 가격에는 숫자만 입력해주세요!");
            return;
        }

        stockManager.saveStocks();
        pendingEdits.remove(uuid);
        player.sendMessage("§a[" + stockName + "] 설정이 수정되었습니다!");
        stockManager.openAdminGUI(player);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        pendingRegistrations.remove(player.getUniqueId());
        pendingEdits.remove(player.getUniqueId());
        pendingSelections.remove(player.getUniqueId());
        String title = player.getOpenInventory().getTitle();
        if (title.equals("§0증권 거래소") || title.equals(StockManager.ADMIN_GUI_TITLE) || title.equals(StockManager.TYPE_SELECT_GUI_TITLE) || title.startsWith("§0레버리지: ")) {
            player.closeInventory();
        }
    }
}