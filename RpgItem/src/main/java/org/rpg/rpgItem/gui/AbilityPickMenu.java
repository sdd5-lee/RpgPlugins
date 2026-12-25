package org.rpg.rpgItem.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.content.ItemDef;

import java.util.List;

/** effects.yml에 준비된 능력을 골라 장비에 넣는 창. */
final class AbilityPickMenu extends PagedMenu<EffectDef> {

    private final String id;

    AbilityPickMenu(Menus menus, String id) {
        super(menus, "§8준비된 능력", 0);
        this.id = id;
    }

    @Override
    List<EffectDef> entries() {
        return List.copyOf(menus.content().get().effects().values());
    }

    @Override
    ItemStack icon(Player player, EffectDef effect) {
        Content content = menus.content().get();
        boolean low = content.item(id) instanceof ItemDef.Equipment def && def.grade().compareTo(effect.minGrade()) < 0;
        return AbilityListMenu.icon(effect, List.of(
                (low ? "§c" : "§7") + content.rule(effect.minGrade()).name() + " 등급부터 넣을 수 있습니다.", "§e클릭하면 넣습니다."));
    }

    @Override
    void onPick(Player player, EffectDef effect, ClickType click) {
        try {
            menus.abilities().add(id, effect.id());
            back(player).run();
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c[장비관리] " + e.getMessage());
        }
    }

    @Override
    Runnable back(Player player) {
        return () -> new AbilityListMenu(menus, id).open(player);
    }
}
