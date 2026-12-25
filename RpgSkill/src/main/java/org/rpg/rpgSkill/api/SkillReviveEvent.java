package org.rpg.rpgSkill.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/**
 * 쓰러진 동료를 일으키는 스킬을 썼을 때 불린다. 쓰러짐을 관리하는 플러그인이 동료를 일으키고
 * {@link #setHandled}를 부른다. 아무도 처리하지 않으면 시전이 실패하고 재사용 대기도 시작하지 않는다.
 */
public class SkillReviveEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final double range;
    private final double healthPercent;
    private boolean handled;

    public SkillReviveEvent(Player caster, double range, double healthPercent) {
        super(caster);
        this.range = range;
        this.healthPercent = healthPercent;
    }

    public double getRange() {
        return range;
    }

    /** 일어난 뒤의 체력. 최대 체력의 %. */
    public double getHealthPercent() {
        return healthPercent;
    }

    public boolean isHandled() {
        return handled;
    }

    public void setHandled(boolean handled) {
        this.handled = handled;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
