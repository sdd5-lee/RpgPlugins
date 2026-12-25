package org.rpg.rpgStat.gui;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.function.IntSupplier;

/** 스탯 초기화권과 조절권. 이름이 아니라 PDC 키로 구분한다. */
public final class StatItems {

    public enum Type {
        RESET("초기화권", "§d스탯 초기화권", List.of("§7우클릭하면 찍은 스탯을", "§7모두 되돌릴 수 있습니다.")),
        ADJUST("조절권", "§b스탯 조절권", List.of("§7우클릭해서 고른 스탯 하나를", "§7최대 %d포인트 되돌립니다."));

        private final String commandName;
        private final String itemName;
        private final List<String> lore;

        Type(String commandName, String itemName, List<String> lore) {
            this.commandName = commandName;
            this.itemName = itemName;
            this.lore = lore;
        }

        public String commandName() {
            return commandName;
        }

        public static Type find(String text) {
            for (Type type : values()) {
                if (type.commandName.equals(text)) return type;
            }
            return null;
        }
    }

    private final NamespacedKey key;
    private final IntSupplier adjustAmount;

    public StatItems(JavaPlugin plugin, IntSupplier adjustAmount) {
        this.key = new NamespacedKey(plugin, "ticket");
        this.adjustAmount = adjustAmount;
    }

    public ItemStack create(Type type, int amount) {
        ItemStack item = new ItemStack(Material.PAPER, amount);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(type.itemName);
        meta.setLore(type.lore.stream().map(line -> line.formatted(adjustAmount.getAsInt())).toList());
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, type.name());
        item.setItemMeta(meta);
        return item;
    }

    /** 초기화권이나 조절권이 아니면 null. */
    public Type typeOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String value = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
        for (Type type : Type.values()) {
            if (type.name().equals(value)) return type;
        }
        return null;
    }

    public boolean has(Player player, Type type) {
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (typeOf(item) == type) return true;
        }
        return false;
    }

    /** 인벤토리에서 한 장을 쓴다. 없으면 false. */
    public boolean consume(Player player, Type type) {
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (typeOf(item) != type) continue;
            if (item.getAmount() > 1) {
                item.setAmount(item.getAmount() - 1);
                player.getInventory().setItem(slot, item);
            } else {
                player.getInventory().setItem(slot, null);
            }
            return true;
        }
        return false;
    }

    /** 인벤토리에 안 들어간 만큼은 발밑에 떨어뜨린다. */
    public void give(Player player, Type type, int amount) {
        int stack = Material.PAPER.getMaxStackSize();
        for (int left = amount; left > 0; left -= stack) {
            for (ItemStack rest : player.getInventory().addItem(create(type, Math.min(left, stack))).values()) {
                player.getWorld().dropItem(player.getLocation(), rest);
            }
        }
    }
}
