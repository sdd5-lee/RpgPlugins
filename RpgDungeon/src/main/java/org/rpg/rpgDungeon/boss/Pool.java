package org.rpg.rpgDungeon.boss;

import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.content.Move;
import org.rpg.rpgDungeon.content.Step;
import org.rpg.rpgDungeon.look.Looks;
import org.rpg.rpgMob.api.FloorMark;

/** 바닥에 남아 1초마다 피해를 주는 자리. */
final class Pool {

    private static final int SECOND = 20;

    private final BossFight fight;
    private final Zone zone;
    private final Step.Strike strike;
    private final Move move;
    private final FloorMark floor;
    private int time;

    Pool(BossFight fight, Zone zone, Step.Strike strike, Move move) {
        this.fight = fight;
        this.zone = zone;
        this.strike = strike;
        this.move = move;
        this.floor = fight.looks().mark(Looks.Phase.POOL, zone.area());
    }

    /** 사라졌으면 true. */
    boolean tick() {
        int every = Looks.Phase.POOL.every();
        if (time++ % every == 0) fight.looks().play(fight.entity(), move.look(), Looks.Phase.POOL, zone.area().withTicks(every));
        if (time % SECOND == 0) {
            for (Player player : fight.arena().standing()) {
                if (!zone.contains(player.getLocation())) continue;
                fight.hurt(player, strike.pool().percent(), strike.kind(), move.name(), false);
                fight.apply(strike.effect(), player);
            }
        }
        if (time < strike.pool().ticks()) return false;
        remove();
        return true;
    }

    void remove() {
        floor.remove();
    }
}
