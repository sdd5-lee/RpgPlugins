package org.rpg.rpgClass.item;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.ItemSource;

/** 직업 변경권과 직업무기 얻기권을 만들고 쓴다. */
public final class Tickets implements ItemSource {

    public static final String NAMESPACE = "rpgclass";

    private final NamespacedKey key;

    public Tickets(Plugin plugin) {
        this.key = new NamespacedKey(plugin, "ticket");
    }

    @Override
    public ItemStack create(String name) {
        Ticket ticket = Ticket.find(name);
        if (ticket == null) return null;
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ticket.title());
        meta.setLore(ticket.lore());
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, ticket.id());
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public boolean matches(String name, ItemStack item) {
        return name.equals(nameOf(item));
    }

    @Override
    public String nameOf(ItemStack item) {
        Ticket ticket = find(item);
        return ticket == null ? null : ticket.id();
    }

    /** 이용권이 아니면 null. */
    public Ticket find(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return Ticket.find(item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING));
    }

    public boolean has(Player player, Ticket ticket) {
        return slotOf(player, ticket) >= 0;
    }

    /** 인벤토리에서 한 장을 쓴다. 없으면 false. */
    public boolean consume(Player player, Ticket ticket) {
        int slot = slotOf(player, ticket);
        if (slot < 0) return false;
        PlayerInventory inventory = player.getInventory();
        ItemStack item = inventory.getItem(slot);
        item.setAmount(item.getAmount() - 1);
        inventory.setItem(slot, item.getAmount() > 0 ? item : null);
        return true;
    }

    private int slotOf(Player player, Ticket ticket) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (find(contents[slot]) == ticket) return slot;
        }
        return -1;
    }
}
