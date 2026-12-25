package org.rpg.rpgMob.link;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.rpg.rpgCore.api.RpgCoreApi;

import java.util.List;

/** RpgCore 형식의 아이템 이름으로 아이템을 만들고 보여 준다. */
public record ItemNames(RpgCoreApi core) {

    /** @throws IllegalArgumentException 없는 아이템이면 */
    public List<ItemStack> create(String name, int amount) {
        return core.createItems(name, amount);
    }

    public boolean exists(String name) {
        try {
            return !core.createItems(name, 1).isEmpty();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** 유저에게 보여 줄 이름. */
    public static String display(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return meta.getDisplayName();
        return item.getType().getKey().getKey().replace('_', ' ');
    }
}
