package org.rpg.rpgClass.api;

import org.bukkit.entity.Player;

/**
 * 다른 플러그인이 쓰는 창구. {@code Bukkit.getServicesManager().load(RpgClassApi.class)}로 얻는다.
 * 모든 메서드는 메인 스레드에서만 부른다. 조건으로 확인할 때는 RpgCore의 "class"와 "class-stage" 조건을 쓴다.
 */
public interface RpgClassApi {

    /** 직업을 고르지 않았으면 null. */
    String getClassId(Player player);

    /** 지금 단계의 이름. 예: "울프헤딘". 직업을 고르지 않았으면 null. */
    String getTitle(Player player);

    /** 전직 단계. 직업을 고르지 않았으면 0, 고른 직후는 1. */
    int getStage(Player player);
}
