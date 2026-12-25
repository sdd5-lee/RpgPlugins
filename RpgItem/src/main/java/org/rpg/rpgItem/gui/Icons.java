package org.rpg.rpgItem.gui;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

final class Icons {

    private Icons() {
    }

    /** 설명 아래에 줄을 덧붙인 복사본. 원본은 바꾸지 않는다. */
    static ItemStack with(ItemStack item, List<String> extra) {
        ItemStack copy = item.clone();
        ItemMeta meta = copy.getItemMeta();
        if (meta == null) return copy;
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add("");
        lore.addAll(extra);
        meta.setLore(lore);
        copy.setItemMeta(meta);
        return copy;
    }

    /** 화면에 보일 개수. 묶음 최대치를 넘으면 최대치까지만 보인다. */
    static ItemStack amount(ItemStack item, int amount) {
        item.setAmount(Math.clamp(amount, 1, item.getMaxStackSize()));
        return item;
    }
}
