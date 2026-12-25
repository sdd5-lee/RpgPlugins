package org.rpg.rpgItem.link;

import org.bukkit.entity.Player;

/** 돈. EconomyCorePlugin이 없으면 {@link #NONE}을 쓴다. */
public interface Money {

    /** 부족하면 아무것도 하지 않고 false. */
    boolean pay(Player player, long amount);

    void give(Player player, long amount);

    Money NONE = new Money() {
        @Override
        public boolean pay(Player player, long amount) {
            return false;
        }

        @Override
        public void give(Player player, long amount) {
            // 돈이 없는 서버에서는 재료만 준다
        }
    };
}
