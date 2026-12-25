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

import java.util.List;

/** 직업 변경권. RpgCore에서는 "rpgclass:change-ticket"으로 부른다. */
public final class ChangeTicket implements ItemSource {

    public static final String NAMESPACE = "rpgclass";
    public static final String NAME = "change-ticket";

    private final NamespacedKey key;

    public ChangeTicket(Plugin plugin) {
        this.key = new NamespacedKey(plugin, "ticket");
    }

    @Override
    public ItemStack create(String name) {
        if (!name.equals(NAME)) return null;
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§d직업 변경권");
        meta.setLore(List.of("§7우클릭하면 다른 직업으로", "§7바꿀 수 있습니다."));
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, NAME);
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public boolean matches(String name, ItemStack item) {
        return name.equals(NAME) && isTicket(item);
    }

    @Override
    public String nameOf(ItemStack item) {
        return isTicket(item) ? NAME : null;
    }

    public boolean isTicket(ItemStack item) {
        return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.STRING);
    }

    public boolean has(Player player) {
        return slotOf(player) >= 0;
    }

    /** 인벤토리에서 한 장을 쓴다. 없으면 false. */
    public boolean consume(Player player) {
        int slot = slotOf(player);
        if (slot < 0) return false;
        PlayerInventory inventory = player.getInventory();
        ItemStack item = inventory.getItem(slot);
        item.setAmount(item.getAmount() - 1);
        inventory.setItem(slot, item.getAmount() > 0 ? item : null);
        return true;
    }

    private int slotOf(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (isTicket(contents[slot])) return slot;
        }
        return -1;
    }
}
