package org.rpg.rpgItem.item;

import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.ItemSource;

import java.util.List;

/** RpgCore의 보상과 조건에서 "rpgitem:이름"을 쓸 수 있게 한다. */
public record RpgItemSource(ItemFactory items) implements ItemSource {

    @Override
    public ItemStack create(String name) {
        List<ItemStack> created = items.create(name, 1);
        return created.isEmpty() ? null : created.getFirst();
    }

    @Override
    public boolean matches(String name, ItemStack item) {
        return name.equals(items.id(item));
    }

    @Override
    public String nameOf(ItemStack item) {
        return items.id(item);
    }
}
