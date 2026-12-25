package org.rpg.rpgMob.link;

import org.bukkit.entity.Player;

import java.util.List;

/** 파티. TeamPlugin이 없으면 {@link #NONE}을 쓴다. */
@FunctionalInterface
public interface Party {

    /** 자기를 포함해 접속 중인 파티원. 파티가 없으면 자기 자신만. */
    List<Player> online(Player player);

    Party NONE = List::of;
}
