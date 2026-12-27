package org.rpg.rpgItem.item;

import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.content.EquipSlot;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.content.OptionDef;
import org.rpg.rpgItem.content.RuneTarget;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.StatModifier;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** 아이템의 이름과 설명을 만든다. */
public final class ItemText {

    private ItemText() {
    }

    public static String name(Content content, ItemDef def) {
        String color = content.rule(def.grade()).color();
        if (def instanceof ItemDef.Equipment) return color + "[" + content.rule(def.grade()).name() + "] " + def.name();
        return color + def.name();
    }

    /** 무기 종류의 이름. 무기나 방패가 아니면 부위의 이름. */
    public static String kind(ItemDef.Equipment def) {
        return def.weaponType() != null ? def.weaponType().name() : def.slot().displayName();
    }

    /** 설명 전체. 아래에 UtilityCore가 인챈트 설명을 덧붙일 수 있다. */
    static List<String> lore(Content content, ItemDef def, ItemData data) {
        List<String> lines = switch (def) {
            case ItemDef.Equipment equipment -> equipment(content, equipment, data);
            case ItemDef.Rune rune -> rune(rune);
            case ItemDef.MaterialItem material -> new ArrayList<>(List.of(material.bossShard() ? "§8보스 조각" : "§8재료"));
        };
        if (!def.lore().isEmpty()) {
            lines.add("");
            def.lore().forEach(line -> lines.add("§7" + line));
        }
        return lines;
    }

    private static List<String> equipment(Content content, ItemDef.Equipment def, ItemData data) {
        List<String> lines = new ArrayList<>();
        lines.add("§7" + kind(def) + " §8| §7아이템 레벨 " + def.level());
        lines.add("§7필요 레벨 §f" + def.requiredLevel());
        if (!def.stats().isEmpty()) {
            lines.add("");
            lines.add("§e◆ 기본 능력치");
            def.stats().forEach(modifier -> lines.add("§f  " + describe(modifier)));
        }

        List<String> options = new ArrayList<>();
        data.options().forEach((id, roll) -> {
            OptionDef option = content.options().get(id);
            if (option != null) options.add("§b  " + describe(optionModifier(content, def, option, roll)));
        });
        if (!options.isEmpty()) {
            lines.add("");
            lines.add("§3◆ 추가 옵션");
            lines.addAll(options);
        }
        for (EffectDef effect : def.effects()) {
            lines.add("");
            lines.add("§6◆ 고유 효과: " + effect.name());
            effect.description().forEach(line -> lines.add("§e  " + line));
        }
        int slots = content.rule(def.grade()).runeSlots();
        if (slots > 0) {
            lines.add("");
            List<String> names = data.runes().stream()
                    .map(id -> content.item(id) instanceof ItemDef.Rune rune ? rune.name() : "§8(없어진 룬)§d").toList();
            int empty = Math.max(0, slots - names.size());
            lines.add("§d◆ 룬 " + "●".repeat(names.size()) + "§8" + "○".repeat(empty));
            names.forEach(rune -> lines.add("§d  " + rune));
        }
        return lines;
    }

    private static List<String> rune(ItemDef.Rune def) {
        List<String> lines = new ArrayList<>();
        for (RuneTarget target : RuneTarget.values()) {
            String enchant = def.enchants().get(target);
            if (enchant == null) continue;
            boolean someArmor = target == RuneTarget.ARMOR && def.armorSlots().size() < EquipSlot.values().length;
            String place = !someArmor ? target.displayName()
                    : def.armorSlots().stream().map(EquipSlot::displayName).collect(Collectors.joining(", "));
            lines.add("§7" + place + ": §d" + enchant + " " + def.tier());
        }
        lines.add("§8/룬 으로 장비에 넣습니다.");
        return lines;
    }

    static StatModifier optionModifier(Content content, ItemDef.Equipment def, OptionDef option, double roll) {
        return option.modifier(def.level(), content.rule(def.grade()).optionMultiplier(), content.optionRollMin(), roll);
    }

    /** 예: "공격력 +12.5", "치명타 확률 +3%" */
    public static String describe(StatModifier modifier) {
        boolean percent = modifier.type() == StatModifier.Type.PERCENT
                || modifier.stat() instanceof DetailStat detail && detail.percentUnit();
        DecimalFormat format = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));
        String number = format.format(Math.abs(modifier.amount()));
        return modifier.stat().displayName() + (modifier.amount() < 0 ? " -" : " +") + number + (percent ? "%" : "");
    }

    /** 분해 결과처럼 아이템과 개수의 목록을 한 줄로 쓴다. */
    public static String amounts(Map<String, Integer> amounts) {
        return String.join(", ", amounts.entrySet().stream().map(entry -> entry.getKey() + "§r " + entry.getValue() + "개").toList());
    }
}
