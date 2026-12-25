package org.rpg.rpgStat.api;

import java.util.Map;
import java.util.Set;

/**
 * RPG 몬스터의 레벨과 기본 스탯.
 *
 * @param attackKind 기본 공격의 피해 종류
 * @param immunities 걸리지 않는 효과의 id 또는 분류(tags). 예: "stun", "control"
 */
public record MobProfile(int level, Map<DetailStat, Double> stats, DamageKind attackKind, Set<String> immunities) {

    public MobProfile {
        stats = Map.copyOf(stats);
        immunities = Set.copyOf(immunities);
        if (attackKind == null) attackKind = DamageKind.PHYSICAL;
    }

    /** 기본 공격이 물리인 몬스터. */
    public MobProfile(int level, Map<DetailStat, Double> stats, Set<String> immunities) {
        this(level, stats, DamageKind.PHYSICAL, immunities);
    }
}
