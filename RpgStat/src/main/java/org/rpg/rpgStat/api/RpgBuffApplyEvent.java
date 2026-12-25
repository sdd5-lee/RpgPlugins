package org.rpg.rpgStat.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 버프나 디버프가 걸리기 직전에 불린다. 취소하거나 시간을 바꿀 수 있다. */
public class RpgBuffApplyEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity target;
    private final LivingEntity source;
    private final String buffId;
    private final int tier;
    private int ticks;
    private boolean cancelled;

    public RpgBuffApplyEvent(LivingEntity target, LivingEntity source, String buffId, int tier, int ticks) {
        this.target = target;
        this.source = source;
        this.buffId = buffId;
        this.tier = tier;
        this.ticks = ticks;
    }

    public LivingEntity getTarget() {
        return target;
    }

    /** 건 대상. 없으면 null. */
    public LivingEntity getSource() {
        return source;
    }

    public String getBuffId() {
        return buffId;
    }

    public int getTier() {
        return tier;
    }

    public int getTicks() {
        return ticks;
    }

    public void setTicks(int ticks) {
        this.ticks = ticks;
    }

    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
