package org.rpg.rpgSkill.api;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 유저가 스킬을 시전하기 직전에 불린다. 취소하면 재사용 대기도 시작하지 않는다. */
public class SkillCastEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String skillId;
    private final int level;
    private final boolean free;
    private boolean cancelled;

    public SkillCastEvent(Player player, String skillId, int level, boolean free) {
        super(player);
        this.skillId = skillId;
        this.level = level;
        this.free = free;
    }

    public String getSkillId() {
        return skillId;
    }

    public int getLevel() {
        return level;
    }

    /** 고유 효과 등으로 재사용 대기 없이 나가는 시전이면 true. 여기서 또 공짜 시전을 하면 끝없이 이어진다. */
    public boolean isFree() {
        return free;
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
