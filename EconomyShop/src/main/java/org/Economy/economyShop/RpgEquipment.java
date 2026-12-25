package org.Economy.economyShop;

import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgItem.api.RpgItemApi;

/** RPG 장비의 견본과 등급. RpgItem이 있을 때만 불러온다. */
final class RpgEquipment {

    private static final String PREFIX = "rpgitem:";
    /** 영웅부터는 보스와 제작으로만 얻는다. */
    private static final Grade HIGHEST = Grade.RARE;

    private final RpgItemApi items = Bukkit.getServicesManager().load(RpgItemApi.class);

    boolean contains(String id) {
        return id.startsWith(PREFIX) && items.isEquipment(name(id));
    }

    ItemStack sample(String id) {
        return items.createSample(name(id));
    }

    boolean isTooHigh(String id) {
        return items.getGrade(sample(id)).compareTo(HIGHEST) > 0;
    }

    boolean isBound(ItemStack item) {
        return items.isBound(item);
    }

    private static String name(String id) {
        return id.substring(PREFIX.length());
    }
}
