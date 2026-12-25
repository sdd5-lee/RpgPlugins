package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgItem.content.CommandText;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.edit.AbilityEditor;

import java.util.ArrayList;
import java.util.List;

/** 장비에 든 능력의 목록. */
final class AbilityListMenu extends EquipmentMenu {

    private static final int[] ABILITY_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
    private static final int PICK_SLOT = 39;
    private static final int COMMAND_SLOT = 41;

    AbilityListMenu(Menus menus, String id) {
        super(menus, id, "§8능력: " + id);
    }

    @Override
    void draw(Player player, ItemDef.Equipment def) {
        for (int i = 0; i < Math.min(def.effects().size(), ABILITY_SLOTS.length); i++) {
            set(ABILITY_SLOTS[i], icon(def.effects().get(i), List.of("§e왼쪽: 고치기 · 쉬프트+오른쪽: 빼기")));
        }
        set(PICK_SLOT, button(Material.BOOKSHELF, "§a준비된 능력 고르기", List.of("§7넣은 뒤에 확률, 재사용 대기, 수치를 바꿀 수 있습니다.")));
        List<String> help = new ArrayList<>(List.of("§7우클릭하거나 때릴 때 명령어를 실행합니다.", "§7클릭하면 채팅으로 입력합니다."));
        help.add("§7쓸 수 있는 자리 표시: " + String.join(" ", CommandText.PLACEHOLDERS));
        set(COMMAND_SLOT, button(Material.COMMAND_BLOCK, "§a명령어 넣기", help));
    }

    static ItemStack icon(EffectDef effect, List<String> extra) {
        List<String> lines = new ArrayList<>();
        effect.description().forEach(line -> lines.add("§e" + line));
        lines.add("");
        lines.addAll(extra);
        Material material = effect.hasCommand() ? Material.COMMAND_BLOCK : effect.minGrade().hasUniqueEffect() ? Material.ENCHANTED_BOOK : Material.BOOK;
        return button(material, "§6" + effect.name(), lines);
    }

    @Override
    void onClick(Player player, ItemDef.Equipment def, int slot, ClickType click) {
        if (slot == PICK_SLOT || slot == COMMAND_SLOT) {
            if (def.effects().size() >= ABILITY_SLOTS.length) {
                player.sendMessage("§c[장비관리] 능력은 " + ABILITY_SLOTS.length + "개까지 넣을 수 있습니다.");
            } else if (slot == PICK_SLOT) {
                new AbilityPickMenu(menus, id).open(player);
            } else {
                AbilityEditor.requireCommandPermission(player);
                askThen(player, "실행할 명령어를 맨 앞의 / 없이 입력하세요.", text -> {
                    AbilityEditor.requireCommandPermission(player);
                    return new AbilityEditMenu(menus, id, menus.abilities().addCommand(id, text));
                });
            }
            return;
        }
        for (int i = 0; i < Math.min(def.effects().size(), ABILITY_SLOTS.length); i++) {
            if (ABILITY_SLOTS[i] != slot) continue;
            String effectId = def.effects().get(i).id();
            if (click == ClickType.SHIFT_RIGHT) attempt(player, () -> menus.abilities().remove(id, effectId));
            else if (click.isLeftClick()) new AbilityEditMenu(menus, id, effectId).open(player);
            return;
        }
    }

    @Override
    void back(Player player) {
        new EquipmentEditMenu(menus, id).open(player);
    }
}
