package org.rpg.rpgStat.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 피해가 확정된 뒤에 불린다. 상태 이상이나 광역 피해 같은 추가 효과는 여기서 처리한다. */
public class RpgDamageAppliedEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity attacker;
    private final LivingEntity victim;
    private final double damage;
    private final boolean critical;
    private final boolean triggerEffects;

    public RpgDamageAppliedEvent(LivingEntity attacker, LivingEntity victim, double damage,
                                 boolean critical, boolean triggerEffects) {
        this.attacker = attacker;
        this.victim = victim;
        this.damage = damage;
        this.critical = critical;
        this.triggerEffects = triggerEffects;
    }

    public LivingEntity getAttacker() {
        return attacker;
    }

    public LivingEntity getVictim() {
        return victim;
    }

    public double getDamage() {
        return damage;
    }

    public boolean isCritical() {
        return critical;
    }

    /** false면 지속 피해나 추가 피해다. 여기서 또 추가 효과를 발동하면 안 된다. */
    public boolean isTriggerEffects() {
        return triggerEffects;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
