package org.rpg.rpgDungeon.look;

import org.bukkit.entity.LivingEntity;
import org.rpg.rpgDungeon.boss.Zone;
import org.rpg.rpgMob.api.EffectArea;
import org.rpg.rpgMob.api.FloorMark;

/** 때릴 자리 하나의 예고. 바닥이 다 차오른 순간에 {@link #strike}를 부른다. */
public final class Telegraph {

    private final Looks looks;
    private final LivingEntity caster;
    private final String look;
    private final Zone zone;
    private final FloorMark floor;

    /** @param ticks 때리기까지의 시간 */
    public Telegraph(Looks looks, LivingEntity caster, String look, Zone zone, int ticks) {
        this.looks = looks;
        this.caster = caster;
        this.look = look;
        this.zone = zone;
        EffectArea area = zone.area().withTicks(ticks);
        this.floor = looks.mark(Looks.Phase.WARN, area);
        looks.play(caster, look, Looks.Phase.WARN, area);
    }

    public Zone zone() {
        return zone;
    }

    public void strike() {
        floor.flash();
        looks.play(caster, look, Looks.Phase.HIT, zone.area());
    }

    /** 때리지 않고 멈췄다. */
    public void cancel() {
        floor.remove();
    }
}
