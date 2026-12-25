package org.rpg.rpgItem.content;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgStat.api.DropStat;
import org.rpg.rpgStat.api.Stat;
import org.rpg.rpgStat.api.StatModifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 장비 하나를 읽는다. 파일을 읽을 때와 게임에서 고칠 때 같은 규칙으로 확인한다. */
public record EquipmentParser(Map<String, WeaponType> weaponTypes, Map<String, EffectDef> effects, EffectParser effectParser) {

    public ItemDef.Equipment parse(String id, ConfigurationSection section) {
        Grade grade = Yaml.grade(section, "grade");
        EquipSlot slot = EquipSlot.find(Yaml.required(section, "slot"));
        if (slot == null) throw new IllegalArgumentException("없는 부위입니다: " + section.getString("slot"));

        String typeId = section.getString("weapon-type");
        WeaponType type = typeId == null ? null : weaponTypes.get(typeId);
        if (typeId != null && type == null) throw new IllegalArgumentException("없는 무기 종류입니다: " + typeId);
        if (slot == EquipSlot.MAINHAND && type == null) throw new IllegalArgumentException("무기에는 weapon-type이 있어야 합니다");

        List<StatModifier> stats = stats(section);
        if (stats.stream().anyMatch(modifier -> modifier.stat() == DropStat.LUCK)) {
            throw new IllegalArgumentException("행운은 랜덤 옵션으로만 붙습니다");
        }
        int level = Math.max(1, section.getInt("level", 1));
        return new ItemDef.Equipment(id, Yaml.text(section, "name", id), Yaml.itemMaterial(section), grade, slot, type, level,
                Math.max(1, section.getInt("required-level", level)), stats, effects(section, grade, slot), Yaml.lines(section, "lore"),
                Yaml.model(section), section.getBoolean("glow"));
    }

    private List<EffectDef> effects(ConfigurationSection section, Grade grade, EquipSlot slot) {
        List<EffectDef> parsed = new ArrayList<>();
        for (Object raw : section.getList("effects", List.of())) {
            EffectDef effect = effect(raw);
            if (grade.compareTo(effect.minGrade()) < 0) {
                throw new IllegalArgumentException(effect.minGrade().hasUniqueEffect()
                        ? "고유 효과는 전설과 신화에만 넣을 수 있습니다: " + effect.id()
                        : "등급이 낮아서 넣을 수 없는 능력입니다: " + effect.id());
            }
            if (!effect.trigger().worksIn(slot)) {
                throw new IllegalArgumentException("우클릭은 손에 드는 장비에만, 좌클릭과 버리기 키는 주로 쓰는 손의 무기에만 쓸 수 있습니다: " + effect.id());
            }
            if (parsed.stream().anyMatch(other -> other.id().equals(effect.id()))) {
                throw new IllegalArgumentException("같은 능력을 두 번 넣을 수 없습니다: " + effect.id());
            }
            parsed.add(effect);
        }
        return List.copyOf(parsed);
    }

    /** 이름만 적으면 effects.yml의 능력 그대로, 값을 적으면 이 장비만의 능력. */
    private EffectDef effect(Object raw) {
        if (raw instanceof Map<?, ?> own) {
            if (!(own.get("id") instanceof String id)) throw new IllegalArgumentException("effects의 능력에 id가 없습니다");
            return effectParser.parse(id, new MemoryConfiguration().createSection("effect", own));
        }
        EffectDef effect = effects.get(String.valueOf(raw));
        if (effect == null) throw new IllegalArgumentException("없는 능력입니다: " + raw);
        return effect;
    }

    /** {@code {attack: 10, "defense%": 5}} 형식. 이름 뒤에 %를 붙이면 비율로 올린다. */
    private static List<StatModifier> stats(ConfigurationSection section) {
        ConfigurationSection raw = section.getConfigurationSection("stats");
        if (raw == null) return List.of();
        List<StatModifier> stats = new ArrayList<>();
        for (String key : raw.getKeys(false)) {
            if (!raw.isInt(key) && !raw.isDouble(key)) throw new IllegalArgumentException("숫자가 아닙니다: stats." + key);
            boolean percent = key.endsWith("%");
            Stat stat = Yaml.stat(percent ? key.substring(0, key.length() - 1) : key);
            stats.add(percent ? StatModifier.percent(stat, raw.getDouble(key)) : StatModifier.flat(stat, raw.getDouble(key)));
        }
        return List.copyOf(stats);
    }
}
