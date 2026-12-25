package org.rpg.rpgDungeon.look;

import org.bukkit.Color;
import org.rpg.rpgDungeon.boss.BossFight;
import org.rpg.rpgDungeon.boss.Zone;
import org.rpg.rpgMob.api.FloorMark;

/** 기믹에서 서거나 가야 하는 자리의 표시. */
public final class SpotMark {

    public static final Color READY = Looks.Phase.SPOT.floor();
    public static final Color FILLED = Color.fromRGB(80, 255, 80);

    private final BossFight fight;
    private final String look;
    private final Zone zone;
    private final FloorMark floor;
    private Color color = READY;
    private int time;

    public SpotMark(BossFight fight, String look, Zone zone) {
        this.fight = fight;
        this.look = look;
        this.zone = zone;
        this.floor = fight.looks().mark(Looks.Phase.SPOT, zone.area());
    }

    public Zone zone() {
        return zone;
    }

    /** 매 틱 부른다. */
    public void show(Color now) {
        if (!now.equals(color)) floor.setColor(now);
        color = now;
        int every = Looks.Phase.SPOT.every();
        if (time++ % every == 0) fight.looks().play(fight.entity(), look, Looks.Phase.SPOT, zone.area().withTicks(every));
    }

    public void remove() {
        floor.remove();
    }
}
