package org.rpg.rpgItem.link;

import org.bukkit.inventory.ItemStack;

/** 룬이 붙이는 인챈트. */
public interface Enchants {

    /** 최대 레벨. 없는 인챈트면 0. */
    int maxLevel(String enchant);

    int level(ItemStack item, String enchant);

    void apply(ItemStack item, String enchant, int level);

    void remove(ItemStack item, String enchant);
}
