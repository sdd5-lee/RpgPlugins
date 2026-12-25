package org.rpg.rpgDungeon.boss;

import org.bukkit.Location;
import org.rpg.rpgDungeon.content.Step;
import org.rpg.rpgMob.api.EffectArea;

/** 보스가 때리거나 유저가 서야 하는 자리. */
public record Zone(EffectArea area) {

    /** 뛰어올라서 피할 수 없게 위아래는 넉넉히 본다. */
    private static final double HEIGHT = 4;

    public static Zone circle(Location origin, double radius) {
        return new Zone(EffectArea.circle(origin, radius, 0));
    }

    /** @param origin 원의 가운데나 부채꼴과 직선의 시작점. yaw가 향하는 쪽이다 */
    public static Zone of(Step.Hit hit, Location origin) {
        return new Zone(new EffectArea(EffectArea.Shape.valueOf(hit.shape().name()), origin, hit.strike().range(), hit.angle(), hit.width(), 0));
    }

    public Location origin() {
        return area.origin().clone();
    }

    /** 반지름이나 길이. */
    public double range() {
        return area.range();
    }

    public boolean contains(Location location) {
        return location.getWorld().equals(area.origin().getWorld()) && Math.abs(location.getY() - area.origin().getY()) <= HEIGHT && area.covers(location);
    }
}
