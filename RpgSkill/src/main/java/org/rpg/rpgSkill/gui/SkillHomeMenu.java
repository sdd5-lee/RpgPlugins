package org.rpg.rpgSkill.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgSkill.skill.SkillCategory;
import org.rpg.rpgSkill.skill.SkillDefinition;
import org.rpg.rpgSkill.skill.SkillType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 스킬 창의 첫 화면. 직업, 공용, 히든 중 하나로 들어간다. */
public final class SkillHomeMenu extends Menu {

    private static final int FIRST_SLOT = 11;
    private static final int GAP = 2;
    private static final int INFO_SLOT = 22;

    private final SkillService service;

    public SkillHomeMenu(Plugin plugin, SkillService service) {
        super(plugin, 3, "§8스킬");
        this.service = service;
    }

    @Override
    protected void draw(Player player) {
        for (SkillCategory category : SkillCategory.values()) set(FIRST_SLOT + category.ordinal() * GAP, icon(player, category));
        set(INFO_SLOT, SkillMenu.pointIcon(player, service));
    }

    private ItemStack icon(Player player, SkillCategory category) {
        List<SkillDefinition> known = service.known(player, category);
        if (category == SkillCategory.HIDDEN && known.isEmpty()) return SkillMenu.decorate(button(Material.GRAY_DYE, "§8???", List.of("§7아직 알 수 없습니다.")), false);
        List<String> lore = new ArrayList<>(List.of("§7배운 스킬: §f" + known.size() + "개"));
        service.upcoming(player, category).stream().findFirst().ifPresent(next -> lore.add("§7다음 스킬: §f" + next.name()
                + (next.level() > 1 ? " §7(" + next.level() + "레벨)" : "")));
        lore.add("§7" + String.join(" · ", Arrays.stream(SkillType.values())
                .map(type -> type.displayName() + " §f" + known.stream().filter(skill -> skill.type() == type).count() + "§7").toList()));
        lore.add("§e클릭하면 엽니다.");
        Material material = switch (category) {
            case CLASS -> Material.DIAMOND_SWORD;
            case COMMON -> Material.BOOK;
            case HIDDEN -> Material.NETHER_STAR;
        };
        return SkillMenu.decorate(button(material, "§a" + category.displayName() + " 스킬", lore), false);
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        for (SkillCategory category : SkillCategory.values()) {
            if (slot != FIRST_SLOT + category.ordinal() * GAP) continue;
            if (category == SkillCategory.HIDDEN && service.known(player, category).isEmpty()) return;
            new SkillMenu(plugin(), service, category).open(player);
        }
    }
}
