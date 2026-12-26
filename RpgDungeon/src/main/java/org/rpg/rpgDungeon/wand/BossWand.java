package org.rpg.rpgDungeon.wand;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgDungeon.content.Boss;

import java.util.List;

/** 운영자가 보스를 소환하는 완드. 고른 보스의 이름을 아이템에 적어 둔다. */
public final class BossWand {

    private final NamespacedKey key;

    public BossWand(Plugin plugin) {
        key = new NamespacedKey(plugin, "boss_wand");
    }

    /** 아직 보스를 고르지 않은 완드. */
    public ItemStack create() {
        ItemStack item = Menu.button(Material.BLAZE_ROD, "", List.of("§7우클릭 §f보스 고르기", "§7좌클릭 §f보고 있는 땅에 소환하기", "§8한 번 죽으면 다시 나오지 않습니다"));
        ItemMeta meta = item.getItemMeta();
        meta.setMaxStackSize(1);
        meta.setEnchantmentGlintOverride(true);
        write(meta, "", "§8고른 보스 없음");
        item.setItemMeta(meta);
        return item;
    }

    public boolean is(ItemStack item) {
        return chosen(item) != null;
    }

    /** 고른 보스의 이름(id). 고르지 않았으면 빈 글자, 완드가 아니면 null. */
    String chosen(ItemStack item) {
        if (item == null || item.getType() != Material.BLAZE_ROD || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    void choose(ItemStack wand, Boss boss) {
        ItemMeta meta = wand.getItemMeta();
        write(meta, boss.id(), "§f" + boss.name());
        wand.setItemMeta(meta);
    }

    private void write(ItemMeta meta, String id, String shown) {
        meta.getPersistentDataContainer().set(key, PersistentDataType.STRING, id);
        meta.setDisplayName("§c보스 소환 완드 §7· " + shown);
    }
}
