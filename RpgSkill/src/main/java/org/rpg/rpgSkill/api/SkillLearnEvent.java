package org.rpg.rpgSkill.api;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** 스킬북, 보상, 명령어로 스킬을 새로 배운 뒤에 불린다. 조건을 채워 저절로 열린 스킬에는 불리지 않는다. */
public class SkillLearnEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String skillId;

    public SkillLearnEvent(Player player, String skillId) {
        super(player);
        this.skillId = skillId;
    }

    public String getSkillId() {
        return skillId;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
