package org.rpg.rpgItem.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.edit.AbilityEditor;

import java.util.List;

/** effects.yml에 준비된 능력을 골라 장비에 넣는 창. */
final class AbilityPickMenu extends PagedMenu<EffectDef> {

    private final Menus menus;
    private final String id;

    AbilityPickMenu(Menus menus, String id, Player player) {
        super(menus.plugin(), "§8준비된 능력", () -> new AbilityListMenu(menus, id).open(player));
        this.menus = menus;
        this.id = id;
    }

    @Override
    protected List<EffectDef> entries(Player player) {
        return List.copyOf(menus.content().get().effects().values());
    }

    @Override
    protected ItemStack icon(Player player, EffectDef effect) {
        return AbilityListMenu.icon(effect, List.of("§e클릭하면 넣습니다."));
    }

    @Override
    protected void onPick(Player player, EffectDef effect, ClickType click) {
        try {
            if (effect.hasCommand()) AbilityEditor.requireCommandPermission(player);
            menus.abilities().add(id, effect.id());
            new AbilityListMenu(menus, id).open(player);
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c[장비관리] " + e.getMessage());
        }
    }
}
