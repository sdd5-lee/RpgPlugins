package org.rpg.rpgMob.link;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.rpg.rpgCore.api.RpgCoreApi;

import java.util.List;
import java.util.function.Function;

/** RpgCore 형식의 아이템 이름과 아이템을 서로 바꾼다. */
public final class ItemNames {

    private final RpgCoreApi core;
    private final Function<ItemStack, String> rpgItem;

    /** @param rpgItem RpgItem 아이템의 이름을 알려 준다. RpgItem 아이템이 아니거나 플러그인이 없으면 null */
    public ItemNames(RpgCoreApi core, Function<ItemStack, String> rpgItem) {
        this.core = core;
        this.rpgItem = rpgItem;
    }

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

    /** 이름으로 다시 만들 수 없는 아이템이면 null. 예: 이름이나 인챈트를 붙인 바닐라 아이템 */
    public String of(ItemStack item) {
        String id = rpgItem.apply(item);
        if (id != null) return "rpgitem:" + id;
        return item.isSimilar(new ItemStack(item.getType())) ? item.getType().getKey().toString() : null;
    }

    /** 유저에게 보여 줄 이름. */
    public static String display(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) return meta.getDisplayName();
        return item.getType().getKey().getKey().replace('_', ' ');
    }
}
