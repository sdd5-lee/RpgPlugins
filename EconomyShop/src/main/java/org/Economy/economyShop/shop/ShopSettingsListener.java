package org.Economy.economyShop.shop;

import org.Economy.economyShop.EconomyShopPlugin;
import org.bukkit.Bukkit;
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
import org.bukkit.inventory.Inventory;

public class ShopSettingsListener implements Listener {

    private final EconomyShopPlugin plugin;

    public ShopSettingsListener(EconomyShopPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ShopSettingsManager settingsManager = plugin.getShopSettingsManager();
        ShopSettingsManager.Session session = settingsManager.getSession(player.getUniqueId());
        if (session == null) return;

        Inventory top = event.getView().getTopInventory();
        boolean isMain = top.equals(session.mainInventory);
        boolean isDetail = top.equals(session.detailInventory);
        if (!isMain && !isDetail) return;

        // 💡 [수정된 핵심 로직] 하단(내 인벤토리) 클릭인지 먼저 확인!
        if (event.getRawSlot() >= top.getSize()) {
            // 내 가방에서 쉬프트 클릭으로 상점 창에 아이템이 날아가는 것만 막음
            // 더블클릭으로 같은 아이템을 모을 때 창에 진열된 아이템이 딸려 오는 것도 막는다
            if (event.isShiftClick() || event.getAction() == InventoryAction.COLLECT_TO_CURSOR) {
                event.setCancelled(true);
            }
            // 일반 클릭(마우스로 내 가방의 아이템을 집는 행위)은 허용해야 하므로 여기서 바로 종료(return)
            return;
        }

        // 💡 상단(상점 GUI)을 클릭했을 때만 클릭 취소 (아이템 마음대로 빼가기 방지)
        event.setCancelled(true);

        if (isMain) {
            // 커서 아이템(마우스에 들고 있는 아이템) 정보도 Manager로 넘김
            settingsManager.handleMainClick(player, event.getRawSlot(), event.getCursor());
        } else {
            settingsManager.handleDetailClick(player, event.getRawSlot(), event.isRightClick());
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;

        ShopSettingsManager settingsManager = plugin.getShopSettingsManager();
        ShopSettingsManager.Session session = settingsManager.getSession(player.getUniqueId());
        if (session == null) return;

        Inventory top = event.getView().getTopInventory();
        if (top.equals(session.mainInventory) || top.equals(session.detailInventory)) {
            // 상단 GUI 쪽에 드래그를 시도하면 취소 (하단 가방 안에서만의 드래그는 허용)
            for (int slot : event.getRawSlots()) {
                if (slot < top.getSize()) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) return;

        ShopSettingsManager settingsManager = plugin.getShopSettingsManager();
        ShopSettingsManager.Session session = settingsManager.getSession(player.getUniqueId());
        if (session == null) return;

        if (session.transitioning) {
            session.transitioning = false;
            return;
        }

        if (session.pendingInput != null) return;

        settingsManager.removeSession(player.getUniqueId());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        plugin.getShopSettingsManager().removeSession(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        ShopSettingsManager settingsManager = plugin.getShopSettingsManager();

        if (!settingsManager.hasPendingInput(player.getUniqueId())) return;

        event.setCancelled(true);
        String message = event.getMessage();

        Bukkit.getScheduler().runTask(plugin, () -> settingsManager.handleChatInput(player, message));
    }
}