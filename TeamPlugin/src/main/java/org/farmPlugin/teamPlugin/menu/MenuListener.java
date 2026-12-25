package org.farmPlugin.teamPlugin.menu;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.plugin.Plugin;

import java.util.function.Consumer;

/** 창의 아이템을 옮기지 못하게 하고 버튼 클릭을 전달한다. */
public final class MenuListener implements Listener {

    private final Plugin plugin;

    public MenuListener(Plugin plugin) {
        this.plugin = plugin;
    }

    /** 플러그인이 꺼지면 클릭을 막을 수 없으므로 열린 창을 닫는다. */
    public static void closeAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (openMenu(player) != null) player.closeInventory();
        }
    }

    private static Menu openMenu(Player player) {
        return player.getOpenInventory().getTopInventory().getHolder() instanceof Menu menu ? menu : null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Menu) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Menu menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || event.getClickedInventory() != menu.getInventory()) return;
        Consumer<Player> button = menu.buttonAt(event.getSlot());
        if (button == null) return;
        // 클릭 이벤트 안에서는 다른 창을 열거나 닫을 수 없어 다음 틱에 한다.
        // 그사이 창이 바뀌었으면 연속 클릭이므로 무시한다.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && openMenu(player) == menu) button.accept(player);
        });
    }
}
