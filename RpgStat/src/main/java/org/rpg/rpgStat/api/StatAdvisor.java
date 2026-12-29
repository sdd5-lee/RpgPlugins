package org.rpg.rpgStat.api;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;

/** 스탯 창에 추천 스탯과 직업 보너스를 알려 주는 쪽. RpgClass가 {@link RpgStatApi#setAdvisor}로 등록한다. */
public interface StatAdvisor {

    /** 먼저 찍을 순서대로. 추천할 것이 없으면 빈 목록. */
    List<GeneralStat> recommended(Player player);

    /** 이 유저가 {@code stat}을 1 찍을 때 직업 때문에 더 오르는 세부 스탯. 없으면 빈 맵. */
    Map<DetailStat, Double> bonus(Player player, GeneralStat stat);
}
