package org.rpg.rpgItem.link;

import org.bukkit.inventory.ItemStack;

import java.util.Map;

/** 룬이 붙이는 인챈트. */
public interface Enchants {

    /** 모든 인챈트의 이름과 설명. */
    Map<String, String> all();

    /** 최대 레벨. 없는 인챈트면 0. */
    int maxLevel(String enchant);

    int level(ItemStack item, String enchant);

    void apply(ItemStack item, String enchant, int level);

    void remove(ItemStack item, String enchant);
}
