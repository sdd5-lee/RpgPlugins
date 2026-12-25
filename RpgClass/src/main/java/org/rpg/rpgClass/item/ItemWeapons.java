package org.rpg.rpgClass.item;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgClass.core.Weapons;
import org.rpg.rpgItem.api.RpgItemApi;

/** RpgItem이 있을 때만 불러온다. */
public record ItemWeapons(RpgItemApi items) implements Weapons {

    @Override
    public String type(ItemStack item) {
        return items.getWeaponType(item);
    }

    @Override
    public boolean canFight(Player player, ItemStack item) {
        return items.isBound(item) || items.isUsable(player, item);
    }

    @Override
    public void bind(ItemStack item) {
        items.bind(item);
    }
}
