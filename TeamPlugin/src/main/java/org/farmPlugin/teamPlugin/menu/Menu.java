package org.farmPlugin.teamPlugin.menu;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** 버튼만 있는 창. RpgCore의 공용 GUI가 올라오면 그것으로 바꾼다. */
public abstract class Menu implements InventoryHolder {

    private final Inventory inventory;
    private final Map<Integer, Consumer<Player>> buttons = new HashMap<>();

    protected Menu(int size, String title) {
        inventory = Bukkit.createInventory(this, size, title);
    }

    @Override
    public final Inventory getInventory() {
        return inventory;
    }

    public final void open(Player player) {
        player.openInventory(inventory);
    }

    protected final void button(int slot, ItemStack icon, Consumer<Player> onClick) {
        inventory.setItem(slot, icon);
        buttons.put(slot, onClick);
    }

    final Consumer<Player> buttonAt(int slot) {
        return buttons.get(slot);
    }

    protected static ItemStack icon(Material material, int amount, String name, List<String> lore) {
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        item.setItemMeta(meta);
        return item;
    }
}
