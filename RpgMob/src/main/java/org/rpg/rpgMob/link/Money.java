package org.rpg.rpgMob.link;

import org.bukkit.entity.Player;

/** 돈을 준다. EconomyCorePlugin이 없으면 {@link #NONE}을 쓴다. */
@FunctionalInterface
public interface Money {

    void give(Player player, long amount);

    Money NONE = (player, amount) -> {
    };
}
