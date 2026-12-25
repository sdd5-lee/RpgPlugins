package org.rpg.rpgStat.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 스킬이나 버프로 실제로 회복했거나 보호막이 피해를 막은 뒤에 불린다. 힐량을 셀 때 쓴다. */
public class RpgHealEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity healer;
    private final LivingEntity target;
    private final double amount;
    private final boolean shield;

    public RpgHealEvent(LivingEntity healer, LivingEntity target, double amount, boolean shield) {
        this.healer = healer;
        this.target = target;
        this.amount = amount;
        this.shield = shield;
    }

    /** 회복시키거나 보호막을 건 대상. */
    public LivingEntity getHealer() {
        return healer;
    }

    public LivingEntity getTarget() {
        return target;
    }

    /** 실제로 찬 체력이나 보호막이 막은 양. 가득 찬 대상에게 준 회복은 들어 있지 않다. */
    public double getAmount() {
        return amount;
    }

    /** 보호막이 막은 양이면 true. */
    public boolean isShield() {
        return shield;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
