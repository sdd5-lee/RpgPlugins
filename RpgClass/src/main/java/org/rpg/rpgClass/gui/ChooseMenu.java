package org.rpg.rpgClass.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgClass.core.ClassConfig;
import org.rpg.rpgClass.core.ClassDefinition;
import org.rpg.rpgClass.core.ClassService;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.GeneralStat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 직업을 고르는 창. */
public final class ChooseMenu extends Menu {

    private static final int FIRST_SLOT = 9;

    private final ClassService service;
    private final Map<Integer, ClassDefinition> shown = new HashMap<>();

    public ChooseMenu(Plugin plugin, ClassService service) {
        super(plugin, 3, "§8직업 고르기");
        this.service = service;
    }

    @Override
    protected void draw(Player player) {
        shown.clear();
        int slot = FIRST_SLOT + (ClassConfig.MAX_CLASSES - service.config().classes().size()) / 2;
        for (ClassDefinition definition : service.config().classes()) {
            shown.put(slot, definition);
            set(slot++, icon(definition, definition.equals(service.definition(player))));
        }
    }

    private ItemStack icon(ClassDefinition definition, boolean current) {
        List<String> lore = new ArrayList<>();
        definition.description().forEach(line -> lore.add("§7" + line));
        lore.add("");
        lore.add("§e★ 추천 스탯: §f" + String.join(" §7다음 §f", definition.recommended().stream().map(GeneralStat::displayName).toList()));
        lore.add("§7피해 종류: §f" + definition.damage());
        lore.add("§7무기: §f" + definition.weaponName());
        lore.add("");
        lore.add("§f" + definition.stat().displayName() + " 1포인트마다");
        service.perPoint(definition.stat()).forEach((stat, amount) -> lore.add(gain(stat, amount)));
        definition.bonus().forEach((stat, amount) -> lore.add(gain(stat, amount) + " §6직업 보너스"));
        lore.add("");
        lore.add(current ? "§a지금 직업입니다" : "§e클릭하여 고르기");
        return clean(button(definition.icon(), (current ? "§a" : "§f") + definition.name(), lore), current);
    }

    private static String gain(DetailStat stat, double amount) {
        return " §7" + stat.displayName() + " §a+" + Numbers.format(amount) + (stat.percentUnit() ? "%" : "");
    }

    /** 아이콘으로 쓴 무기의 공격력 같은 바닐라 설명을 숨긴다. */
    static ItemStack clean(ItemStack item, boolean glint) {
        ItemMeta meta = item.getItemMeta();
        meta.addItemFlags(ItemFlag.values());
        if (glint) meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
        return item;
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        ClassDefinition target = shown.get(slot);
        if (target == null || !service.isLoaded(player)) return;
        String problem = service.chooseProblem(player, target);
        if (problem != null) {
            service.core().sendNotice(player, "§c[직업] " + problem);
            return;
        }
        new ConfirmMenu(plugin(), "§8" + target.name(), "§f이 직업을 고르시겠습니까?", service.chooseDetails(player), () -> {
            String late = service.isLoaded(player) ? service.choose(player, target.id()) : null;
            if (late != null) player.sendMessage("§c[직업] " + late);
        }, () -> open(player)).open(player);
    }
}
