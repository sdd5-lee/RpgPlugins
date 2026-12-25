package org.rpg.rpgStat.api;

import java.util.EnumMap;
import java.util.Map;

/** 계산이 끝난 스탯. 만든 뒤에는 바뀌지 않는다. */
public final class StatSnapshot {

    private final int level;
    private final EnumMap<GeneralStat, Double> general;
    private final EnumMap<DetailStat, Double> detail;
    private final double luck;

    public StatSnapshot(int level, Map<GeneralStat, Double> general, Map<DetailStat, Double> detail, double luck) {
        this.level = level;
        this.general = new EnumMap<>(GeneralStat.class);
        this.general.putAll(general);
        this.detail = new EnumMap<>(DetailStat.class);
        this.detail.putAll(detail);
        this.luck = luck;
    }

    public int level() {
        return level;
    }

    public double get(GeneralStat stat) {
        return general.getOrDefault(stat, 0.0);
    }

    public double get(DetailStat stat) {
        return detail.getOrDefault(stat, 0.0);
    }

    /** 0부터 100까지. 드롭에만 쓰고 전투에는 쓰지 않는다. */
    public double luck() {
        return luck;
    }
}
