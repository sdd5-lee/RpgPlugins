package org.rpg.rpgMob.content;

import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DetailStat;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 등록한 몬스터 한 종류.
 *
 * @param id     MythicMobs의 몬스터 이름
 * @param stats  역할 값에 곱하는 배율. exp와 money도 같다
 */
public record MobDef(String id, Role role, int minLevel, int maxLevel, DamageKind attackKind, Map<DetailStat, Double> stats,
                     double exp, double money, Set<String> immunities, List<Drop> drops) {

    public MobDef {
        stats = Map.copyOf(stats);
        immunities = Set.copyOf(immunities);
        drops = List.copyOf(drops);
    }
}
