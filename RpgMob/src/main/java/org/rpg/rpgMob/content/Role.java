package org.rpg.rpgMob.content;

import org.rpg.rpgStat.api.DetailStat;

import java.util.Map;

/**
 * 몬스터의 역할. 숫자는 모두 레벨별 기본값에 곱하는 배율이다.
 *
 * @param elite 사냥터의 공통 드롭과 몬스터 수 한도에서 빠지는 역할
 */
public record Role(String id, String name, boolean elite, Map<DetailStat, Double> stats, double exp, double money) {

    public Role {
        stats = Map.copyOf(stats);
    }
}
