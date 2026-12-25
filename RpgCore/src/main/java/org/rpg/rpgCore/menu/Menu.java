package org.rpg.rpgCore.menu;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * 모든 창의 바탕. 아이템을 꺼내거나 넣지 못하게 막는 일, 빠른 연속 클릭을 무시하는 일,
 * 플러그인이 꺼질 때 닫는 일은 {@link MenuListener}가 맡는다.
 */
public abstract class Menu implements InventoryHolder {

    private final Plugin plugin;
    private final Inventory inventory;
    long lastClick;

    /** @param rows 줄 수. 1부터 6까지 */
    protected Menu(Plugin plugin, int rows, String title) {
        this.plugin = plugin;
        this.inventory = Bukkit.createInventory(this, rows * 9, title);
    }

    /** 빈 창에 내용을 채운다. */
    protected abstract void draw(Player player);

    /** 창의 칸을 눌렀을 때. 다음 틱에 부르므로 다른 창을 열거나 닫아도 된다. */
    protected abstract void onClick(Player player, int slot, ClickType click);

    /**
     * 창이 열린 채로 아래쪽 자기 인벤토리를 눌렀을 때. 아이템을 창에 옮기지 않고 고르게 할 때 쓴다.
     * 다음 틱에 부르므로 그 칸의 아이템을 다시 확인해야 한다.
     *
     * @param slot {@link org.bukkit.inventory.PlayerInventory}의 칸 번호
     */
    protected void onOwnClick(Player player, int slot, ClickType click) {
    }

    public final void open(Player player) {
        refresh(player);
        lastClick = System.nanoTime(); // 빠르게 두 번 누른 것의 두 번째가 방금 열린 창의 버튼을 누르지 않게 한다
        player.openInventory(inventory);
    }

    /** 내용을 다시 그린다. */
    public final void refresh(Player player) {
        inventory.clear();
        draw(player);
    }

    public final Plugin plugin() {
        return plugin;
    }

    protected final void set(int slot, ItemStack item) {
        inventory.setItem(slot, item);
    }

    public final boolean isOpenFor(Player player) {
        return player.getOpenInventory().getTopInventory().getHolder() == this;
    }

    @Override
    public final Inventory getInventory() {
        return inventory;
    }

    /** 이름과 설명이 있는 버튼. */
    public static ItemStack button(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }
}
