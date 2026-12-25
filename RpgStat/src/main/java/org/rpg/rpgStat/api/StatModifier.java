package org.rpg.rpgStat.api;

import java.util.Objects;

/**
 * 스탯 변화 하나. FLAT은 그대로 더하고, PERCENT는 다른 PERCENT와 더한 뒤 한 번만 곱한다.
 * 단위가 %인 세부 스탯은 두 방식 모두 그대로 더한다.
 */
public record StatModifier(Stat stat, Type type, double amount) {

    public enum Type { FLAT, PERCENT }

    public StatModifier {
        Objects.requireNonNull(stat, "stat");
        Objects.requireNonNull(type, "type");
        if (!Double.isFinite(amount)) throw new IllegalArgumentException("스탯 수치가 올바르지 않습니다: " + amount);
    }

    public static StatModifier flat(Stat stat, double amount) {
        return new StatModifier(stat, Type.FLAT, amount);
    }

    public static StatModifier percent(Stat stat, double amount) {
        return new StatModifier(stat, Type.PERCENT, amount);
    }
}
