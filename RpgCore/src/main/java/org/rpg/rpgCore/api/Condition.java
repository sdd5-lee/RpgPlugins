package org.rpg.rpgCore.api;

import org.bukkit.entity.Player;

/** 유저가 만족해야 하는 조건 하나. */
public interface Condition {

    boolean test(Player player);

    /** 유저에게 보여 줄 조건과 지금 상태. 예: "레벨 30 이상 (지금 12)" */
    String describe(Player player);
}
