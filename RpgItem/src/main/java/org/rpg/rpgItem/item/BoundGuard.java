package org.rpg.rpgItem.item;

import org.bukkit.GameMode;
import org.bukkit.Tag;
import org.bukkit.entity.Allay;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.menu.Menu;

import java.util.Set;

/** 거래할 수 없게 묶은 장비가 다른 유저에게 넘어가지 않게 막는다. 없애려면 분해한다. */
public final class BoundGuard implements Listener {

    /** 자기만 쓰는 창. 자기 인벤토리만 열었을 때의 위쪽 창은 CRAFTING이다. */
    private static final Set<InventoryType> OWN = Set.of(InventoryType.CRAFTING, InventoryType.CREATIVE, InventoryType.ENDER_CHEST);

    private final ItemFactory items;
    private final RpgCoreApi core;

    public BoundGuard(ItemFactory items, RpgCoreApi core) {
        this.items = items;
        this.core = core;
    }

    private void deny(Cancellable event, HumanEntity who, String reason) {
        event.setCancelled(true);
        if (who instanceof Player player) core.sendNotice(player, "§c[장비] 거래할 수 없는 장비라서 " + reason);
    }

    /** 관리자는 크리에이티브 모드에서 상자나 보상 창에 넣을 수 있다. */
    private static boolean isFree(HumanEntity player) {
        return player.getGameMode() == GameMode.CREATIVE && player.hasPermission("rpgitem.admin");
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (items.isBound(event.getItemDrop().getItemStack()) && !isFree(event.getPlayer())) {
            deny(event, event.getPlayer(), "버릴 수 없습니다. 없애려면 §f/분해§c를 쓰세요.");
        }
    }

    /** 인벤토리 세이브를 껐을 때도 남이 주울 수 없게 한다. */
    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(items::isBound);
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        ItemStack cursor = event.getCursor();
        ItemStack clicked = event.getCurrentItem();
        boolean stored = isBundle(clicked) && items.isBound(cursor) || isBundle(cursor) && items.isBound(clicked)
                || isShared(event.getView().getTopInventory()) && items.isBound(movedToTop(event));
        if (stored && !isFree(event.getWhoClicked())) deny(event, event.getWhoClicked(), "넣을 수 없습니다.");
    }

    /** 이 클릭으로 위쪽 창에 들어갈 아이템. 없으면 null. */
    private static ItemStack movedToTop(InventoryClickEvent event) {
        if (event.getClickedInventory() != event.getView().getTopInventory()) return event.isShiftClick() ? event.getCurrentItem() : null;
        PlayerInventory own = event.getWhoClicked().getInventory();
        if (event.getClick() == ClickType.NUMBER_KEY) return own.getItem(event.getHotbarButton());
        return event.getClick() == ClickType.SWAP_OFFHAND ? own.getItemInOffHand() : event.getCursor();
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        Inventory top = event.getView().getTopInventory();
        if (!isShared(top) || !items.isBound(event.getOldCursor()) || isFree(event.getWhoClicked())) return;
        if (event.getRawSlots().stream().anyMatch(slot -> slot < top.getSize())) deny(event, event.getWhoClicked(), "넣을 수 없습니다.");
    }

    /** 우리 창은 아이템을 옮기지 않고 클릭만 받는다. */
    private static boolean isShared(Inventory top) {
        return !OWN.contains(top.getType()) && !(top.getHolder() instanceof Menu);
    }

    private static boolean isBundle(ItemStack item) {
        return item != null && Tag.ITEMS_BUNDLES.isTagged(item.getType());
    }

    @EventHandler(ignoreCancelled = true)
    public void onGive(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof ItemFrame) && !(event.getRightClicked() instanceof Allay)) return;
        if (items.isBound(event.getPlayer().getInventory().getItem(event.getHand())) && !isFree(event.getPlayer())) {
            deny(event, event.getPlayer(), "줄 수 없습니다.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        if (items.isBound(event.getPlayerItem()) && !isFree(event.getPlayer())) deny(event, event.getPlayer(), "줄 수 없습니다.");
    }
}
