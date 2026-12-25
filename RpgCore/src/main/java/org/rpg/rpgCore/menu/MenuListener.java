package org.rpg.rpgCore.menu;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

/** 모든 {@link Menu}의 클릭을 처리한다. */
public final class MenuListener implements Listener {

    /** 이보다 빠른 연속 클릭은 무시한다. */
    private static final long CLICK_INTERVAL = 150_000_000L;

    // 다른 플러그인이 취소를 풀지 못하도록 가장 늦게 막는다. 이미 취소됐어도 창의 버튼은 동작해야 한다
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() == null) return;
        if (event.getClick() == ClickType.DOUBLE_CLICK) return; // 앞의 클릭 두 번에 이어 한 번 더 들어온다

        long now = System.nanoTime();
        if (menu.lastClick != 0 && now - menu.lastClick < CLICK_INTERVAL) return;
        menu.lastClick = now;
        boolean top = event.getClickedInventory() == event.getView().getTopInventory();
        int slot = event.getSlot();
        ClickType click = event.getClick();
        // 클릭 이벤트 안에서 창을 열거나 닫으면 안 되므로 다음 틱에 처리한다
        Bukkit.getScheduler().runTask(menu.plugin(), () -> {
            if (!menu.isOpenFor(player)) return;
            if (top) menu.onClick(player, slot, click);
            else menu.onOwnClick(player, slot, click);
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        closeAll(event.getPlugin());
    }

    /** @param owner null이면 모든 창 */
    public static void closeAll(Plugin owner) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof Menu menu
                    && (owner == null || menu.plugin().equals(owner))) player.closeInventory();
        }
    }
}
