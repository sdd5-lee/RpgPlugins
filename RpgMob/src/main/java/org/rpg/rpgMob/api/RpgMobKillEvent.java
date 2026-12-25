package org.rpg.rpgMob.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.List;

/** 주인이 있는 RPG 몬스터가 죽고 보상을 모두 준 뒤에 불린다. 도감과 퀘스트의 처치 수를 셀 때 쓴다. */
public class RpgMobKillEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity entity;
    private final MobView mob;
    private final Player owner;
    private final List<Player> sharers;

    public RpgMobKillEvent(LivingEntity entity, MobView mob, Player owner, List<Player> sharers) {
        this.entity = entity;
        this.mob = mob;
        this.owner = owner;
        this.sharers = List.copyOf(sharers);
    }

    public LivingEntity getEntity() {
        return entity;
    }

    public MobView getMob() {
        return mob;
    }

    /** 전리품을 받은 유저. */
    public Player getOwner() {
        return owner;
    }

    /** 주인을 포함해 경험치를 나눠 받은 유저들. */
    public List<Player> getSharers() {
        return sharers;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
