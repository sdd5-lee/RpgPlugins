package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.item.ItemText;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.api.Stat;
import org.rpg.rpgStat.api.StatModifier;

import java.util.List;

/** 장비의 기본 스탯을 고치는 창. */
final class StatEditMenu extends EquipmentMenu {

    private static final int[] DETAIL_SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25};
    private static final int[] GENERAL_SLOTS = {29, 30, 31, 32, 33};
    private static final int MODE_SLOT = 49;
    private static final double LIMIT = 100_000;

    /** 비율(%)로 올리는 값을 고치는 중인지. */
    private boolean percent;

    StatEditMenu(Menus menus, String id) {
        super(menus, id, "§8세부 스탯: " + id);
    }

    @Override
    void draw(Player player, ItemDef.Equipment def) {
        for (int i = 0; i < DetailStat.values().length; i++) drawStat(def, DETAIL_SLOTS[i], DetailStat.values()[i]);
        for (int i = 0; i < GeneralStat.values().length; i++) drawStat(def, GENERAL_SLOTS[i], GeneralStat.values()[i]);
        set(MODE_SLOT, button(percent ? Material.COMPARATOR : Material.REPEATER, percent ? "§f비율로 올리기 (%)" : "§f그대로 더하기",
                List.of("§7클릭하면 다른 방식의 값을 고칩니다.", "§7한 스탯에 두 방식을 함께 쓸 수 있습니다.")));
    }

    private void drawStat(ItemDef.Equipment def, int slot, Stat stat) {
        if (!usable(stat)) return;
        double value = value(def, stat);
        set(slot, button(value == 0 ? Material.GRAY_DYE : Material.LIME_DYE,
                value == 0 ? "§7" + stat.displayName() + " 없음" : "§a" + ItemText.describe(modifier(stat, value)),
                List.of(STEP_HELP, TYPE_HELP, "§70이면 붙지 않습니다.")));
    }

    /** 값 자체가 %인 스탯은 비율로 올릴 수 없다. */
    private boolean usable(Stat stat) {
        return !percent || !(stat instanceof DetailStat detail && detail.percentUnit());
    }

    private StatModifier modifier(Stat stat, double value) {
        return percent ? StatModifier.percent(stat, value) : StatModifier.flat(stat, value);
    }

    private double value(ItemDef.Equipment def, Stat stat) {
        StatModifier.Type type = percent ? StatModifier.Type.PERCENT : StatModifier.Type.FLAT;
        return def.stats().stream().filter(modifier -> modifier.stat() == stat && modifier.type() == type).mapToDouble(StatModifier::amount).sum();
    }

    @Override
    void onClick(Player player, ItemDef.Equipment def, int slot, ClickType click) {
        if (slot == MODE_SLOT) {
            percent = !percent;
            refresh(player);
            return;
        }
        Stat stat = statAt(slot);
        if (stat == null || !usable(stat)) return;
        // 1씩 올리면 너무 큰 스탯
        double step = stat == DetailStat.LIFESTEAL || stat == DetailStat.HEALTH_REGEN ? 0.1 : 1;
        // 창을 연 뒤에 방식을 바꿔도, 채팅으로 물어본 방식의 값을 바꾼다
        String key = "stats." + stat.id() + (percent ? "%" : "");
        number(player, click, stat.displayName(), value(def, stat), step, -LIMIT, LIMIT,
                value -> menus.editor().change(id, draft -> draft.set(key, value == 0 ? null : compact(value))));
    }

    private static Stat statAt(int slot) {
        for (int i = 0; i < DetailStat.values().length; i++) {
            if (DETAIL_SLOTS[i] == slot) return DetailStat.values()[i];
        }
        for (int i = 0; i < GeneralStat.values().length; i++) {
            if (GENERAL_SLOTS[i] == slot) return GeneralStat.values()[i];
        }
        return null;
    }

    @Override
    void back(Player player) {
        new EquipmentEditMenu(menus, id).open(player);
    }
}
