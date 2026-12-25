package org.rpg.rpgStat.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 최종 스탯을 다시 계산한 뒤에 불린다. */
public class RpgStatChangeEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity entity;
    private final StatSnapshot stats;

    public RpgStatChangeEvent(LivingEntity entity, StatSnapshot stats) {
        this.entity = entity;
        this.stats = stats;
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public StatSnapshot getStats() {
        return stats;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
