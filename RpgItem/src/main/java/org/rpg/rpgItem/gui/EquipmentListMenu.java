package org.rpg.rpgItem.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgItem.content.ItemDef;

import java.util.List;

/** 고칠 장비를 고르는 창. 뒤로 가면 설정 창이 나온다. */
final class EquipmentListMenu extends PagedMenu<ItemDef.Equipment> {

    private final Menus menus;

    EquipmentListMenu(Menus menus, Player player) {
        super(menus.plugin(), "§8고칠 장비", () -> menus.settings(player));
        this.menus = menus;
    }

    @Override
    protected List<ItemDef.Equipment> entries(Player player) {
        return menus.content().get().items().values().stream()
                .filter(ItemDef.Equipment.class::isInstance).map(ItemDef.Equipment.class::cast).toList();
    }

    @Override
    protected ItemStack icon(Player player, ItemDef.Equipment def) {
        return Icons.with(menus.items().sample(def), List.of("§8" + def.id(), "§e클릭하면 편집 창을 엽니다."));
    }

    @Override
    protected void onPick(Player player, ItemDef.Equipment def, ClickType click) {
        new EquipmentEditMenu(menus, def.id()).open(player);
    }
}
