package org.rpg.rpgCore.settings;

import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

final class Icons {

    private Icons() {
    }

    /** 설명 아래에 줄을 덧붙인 복사본. 원본은 바꾸지 않는다. */
    static ItemStack with(ItemStack item, String... extra) {
        ItemStack copy = item.clone();
        ItemMeta meta = copy.getItemMeta();
        if (meta == null) return copy;
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.addAll(List.of(extra));
        meta.setLore(lore);
        copy.setItemMeta(meta);
        return copy;
    }
}
