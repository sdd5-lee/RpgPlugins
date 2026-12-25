package org.rpg.rpgDungeon.boss;

import org.bukkit.Color;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.content.Step;

/** 바닥에 남아 1초마다 피해를 주는 자리. */
final class Pool {

    private static final int SECOND = 20;
    private static final int DRAW_TICKS = 10;
    private static final Color COLOR = Color.fromRGB(120, 40, 160);

    private final BossFight fight;
    private final Zone zone;
    private final Step.Strike strike;
    private final String name;
    private int time;

    Pool(BossFight fight, Zone zone, Step.Strike strike, String name) {
        this.fight = fight;
        this.zone = zone;
        this.strike = strike;
        this.name = name;
    }

    /** 사라졌으면 true. */
    boolean tick() {
        if (time++ % DRAW_TICKS == 0) zone.draw(COLOR, 0.5);
        if (time % SECOND == 0) {
            for (Player player : fight.run().standing()) {
                if (!zone.contains(player.getLocation())) continue;
                fight.hurt(player, strike.pool().percent(), strike.kind(), name, false);
                fight.apply(strike.effect(), player);
            }
        }
        return time >= strike.pool().ticks();
    }
}
