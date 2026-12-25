package org.rpg.rpgItem.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.content.ItemDef;

import java.util.List;

/** 고칠 장비를 고르는 창. */
final class EquipmentListMenu extends PagedMenu<ItemDef.Equipment> {

    EquipmentListMenu(Menus menus) {
        super(menus, "§8고칠 장비", 0);
    }

    @Override
    List<ItemDef.Equipment> entries() {
        return menus.content().get().items().values().stream()
                .filter(ItemDef.Equipment.class::isInstance).map(ItemDef.Equipment.class::cast).toList();
    }

    @Override
    ItemStack icon(Player player, ItemDef.Equipment def) {
        return Icons.with(menus.items().sample(def), List.of("§8" + def.id(), "§e클릭하면 편집 창을 엽니다."));
    }

    @Override
    void onPick(Player player, ItemDef.Equipment def, ClickType click) {
        new EquipmentEditMenu(menus, def.id()).open(player);
    }
}
