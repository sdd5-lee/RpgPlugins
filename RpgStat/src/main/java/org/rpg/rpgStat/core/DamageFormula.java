package org.rpg.rpgStat.core;

/** 비율식 데미지: 공격력 × K ÷ (K + 방어력), K = base + perLevel × 공격자 레벨. */
public record DamageFormula(double base, double perLevel) {

    public double constant(int attackerLevel) {
        return Math.max(1, base + perLevel * Math.max(1, attackerLevel));
    }

    public double mitigate(double attack, double defense, int attackerLevel) {
        double k = constant(attackerLevel);
        return Math.max(0, attack) * k / (k + Math.max(0, defense));
    }

    /** 방어 관통(%)만큼 방어력을 뺀 값. */
    public static double pierce(double defense, double penetrationPercent) {
        return Math.max(0, defense) * (1 - Math.clamp(penetrationPercent, 0, 100) / 100.0);
    }
}
