package org.rpg.rpgStat.core;

import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.DropStat;
import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.api.StatModifier;
import org.rpg.rpgStat.api.StatSnapshot;

import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/** 기본값, 찍은 포인트, 장비와 버프의 변화를 합쳐 최종 스탯을 만든다. */
public final class StatCalculator {

    private final Map<GeneralStat, Map<DetailStat, Double>> perPoint;
    private final Map<DetailStat, Double> caps;
    private final double luckCap;

    public StatCalculator(Map<GeneralStat, Map<DetailStat, Double>> perPoint, Map<DetailStat, Double> caps, double luckCap) {
        this.perPoint = perPoint;
        this.caps = caps;
        this.luckCap = luckCap;
    }

    public Map<DetailStat, Double> perPoint(GeneralStat stat) {
        return Collections.unmodifiableMap(perPoint.getOrDefault(stat, Map.of()));
    }

    /** @param isPlayer 최대 체력의 상한은 유저에게만 적용한다. 정예와 보스의 체력은 이 값을 넘는다 */
    public StatSnapshot calculate(int level, Map<DetailStat, Double> base, Map<GeneralStat, Integer> points,
                                  Collection<StatModifier> modifiers, boolean isPlayer) {
        double[] generalFlat = new double[GeneralStat.values().length];
        double[] generalPercent = new double[generalFlat.length];
        double[] detailFlat = new double[DetailStat.values().length];
        double[] detailPercent = new double[detailFlat.length];
        double luck = 0;

        for (StatModifier modifier : modifiers) {
            boolean percent = modifier.type() == StatModifier.Type.PERCENT;
            switch (modifier.stat()) {
                case GeneralStat stat -> (percent ? generalPercent : generalFlat)[stat.ordinal()] += modifier.amount();
                case DetailStat stat ->
                        (percent && !stat.percentUnit() ? detailPercent : detailFlat)[stat.ordinal()] += modifier.amount();
                case DropStat ignored -> luck += modifier.amount();
            }
        }

        Map<GeneralStat, Double> general = new EnumMap<>(GeneralStat.class);
        for (GeneralStat stat : GeneralStat.values()) {
            int i = stat.ordinal();
            // 일반 스탯이 없는 몬스터도 디버프의 영향을 받도록 음수를 허용한다
            double value = (points.getOrDefault(stat, 0) + generalFlat[i]) * (1 + generalPercent[i] / 100.0);
            general.put(stat, value);
            perPoint.getOrDefault(stat, Map.of()).forEach((target, amount) -> detailFlat[target.ordinal()] += amount * value);
        }

        Map<DetailStat, Double> detail = new EnumMap<>(DetailStat.class);
        for (DetailStat stat : DetailStat.values()) {
            int i = stat.ordinal();
            double value = (base.getOrDefault(stat, 0.0) + detailFlat[i]) * Math.max(0, 1 + detailPercent[i] / 100.0);
            double cap = stat == DetailStat.MAX_HEALTH && !isPlayer ? Double.MAX_VALUE : caps.getOrDefault(stat, Double.MAX_VALUE);
            detail.put(stat, Math.clamp(value, minimum(stat), Math.max(minimum(stat), cap)));
        }
        return new StatSnapshot(level, general, detail, Math.clamp(luck, 0, luckCap));
    }

    private static double minimum(DetailStat stat) {
        return switch (stat) {
            case MAX_HEALTH -> 1;
            case CRIT_DAMAGE -> 100;
            case ATTACK_SPEED, MOVE_SPEED -> -90; // 디버프로 느려질 수 있다
            default -> 0;
        };
    }
}
