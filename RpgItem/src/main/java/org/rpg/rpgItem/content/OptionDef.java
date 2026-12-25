package org.rpg.rpgItem.content;

import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgStat.api.Stat;
import org.rpg.rpgStat.api.StatModifier;

import java.util.Set;

/** 랜덤 옵션 하나. */
public record OptionDef(String id, Stat stat, StatModifier.Type type, double base, double perLevel, double weight,
                        Grade minGrade, Set<EquipSlot> slots) {

    public boolean allowed(EquipSlot slot, Grade grade) {
        return slots.contains(slot) && grade.compareTo(minGrade) >= 0;
    }

    /** @param roll 0부터 1까지. 아이템에 저장된 무작위 비율 */
    public StatModifier modifier(int itemLevel, double gradeMultiplier, double rollMin, double roll) {
        double value = (base + perLevel * itemLevel) * gradeMultiplier * (rollMin + (1 - rollMin) * roll);
        double unit = Math.abs(value) < 1 ? 100 : 10;
        return new StatModifier(stat, type, Math.round(value * unit) / unit);
    }
}
