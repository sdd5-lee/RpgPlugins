package org.rpg.rpgSkill.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgSkill.hotbar.SkillKey;
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgSkill.skill.SkillDefinition;

import java.util.List;

/** 스킬 하나를 어느 키로 쓸지 고르는 창. 위에는 키, 그 아래에는 지금 그 키에 있는 스킬이 나온다. */
final class EquipMenu extends Menu {

    private static final int SKILL_SLOT = 4;
    /** 핫바 3번부터 8번까지의 순서와 같다. */
    private static final int[] COLUMNS = {1, 2, 3, 5, 6, 7};
    private static final int KEY_ROW = 9;
    private static final int CURRENT_ROW = 18;
    private static final int BACK_SLOT = 31;

    private final SkillService service;
    private final SkillDefinition skill;
    private final Runnable back;

    /** @param back 등록했거나 뒤로 버튼을 눌렀을 때 할 일 */
    EquipMenu(Plugin plugin, SkillService service, SkillDefinition skill, Runnable back) {
        super(plugin, 4, "§8어느 키로 쓸까요?");
        this.service = service;
        this.skill = skill;
        this.back = back;
    }

    @Override
    protected void draw(Player player) {
        set(SKILL_SLOT, SkillMenu.decorate(button(skill.icon(), "§a" + skill.name(), service.blocksWithWeapon(player) ? List.of("§7쓸 키를 고르세요.", "§7방패를 들면 우클릭은 막기입니다.") : List.of("§7쓸 키를 고르세요.")), true));
        for (int i = 0; i < SkillService.SLOTS; i++) {
            SkillDefinition current = service.equipped(player, i);
            List<String> lore = List.of(current == null ? "§e클릭하면 등록합니다." : current.equals(skill) ? "§a지금 이 키에 있습니다."
                    : "§e클릭하면 바꿉니다. §7지금: " + current.name());
            ItemStack key = button(current == null ? Material.WHITE_STAINED_GLASS_PANE : Material.LIME_STAINED_GLASS_PANE, "§e" + SkillKey.of(i).displayName(service.blocksWithWeapon(player)), lore);
            set(KEY_ROW + COLUMNS[i], key);
            if (current != null) set(CURRENT_ROW + COLUMNS[i], SkillMenu.decorate(button(current.icon(), "§a" + current.name(), lore), current.equals(skill)));
        }
        set(BACK_SLOT, button(Material.OAK_DOOR, "§f뒤로", List.of()));
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot == BACK_SLOT) {
            back.run();
            return;
        }
        for (int i = 0; i < SkillService.SLOTS; i++) {
            if (slot != KEY_ROW + COLUMNS[i] && slot != CURRENT_ROW + COLUMNS[i]) continue;
            String problem = service.equip(player, i, skill);
            SkillMenu.report(player, problem);
            if (problem == null) player.sendMessage("§e[스킬] §a" + skill.name() + "§f 스킬을 §e" + SkillKey.of(i).displayName(service.blocksWithWeapon(player)) + "§f에 등록했습니다.");
            back.run();
        }
    }
}
