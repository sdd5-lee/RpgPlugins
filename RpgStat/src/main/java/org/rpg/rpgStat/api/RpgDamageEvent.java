package org.rpg.rpgStat.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 피해를 확정하기 전에 불린다. 공격력, 방어력, 치명타, 최종 배율을 바꾸거나 취소할 수 있다. */
public class RpgDamageEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity attacker;
    private final LivingEntity victim;
    private final Projectile projectile;
    private final DamageKind kind;
    private final boolean basicAttack;
    private final boolean triggerEffects;
    private double attack;
    private double defense;
    private boolean critical;
    private double multiplier;
    private boolean cancelled;

    public RpgDamageEvent(LivingEntity attacker, LivingEntity victim, Projectile projectile, DamageKind kind,
                          boolean basicAttack, double attack, double defense,
                          boolean critical, double multiplier, boolean triggerEffects) {
        this.attacker = attacker;
        this.victim = victim;
        this.projectile = projectile;
        this.kind = kind;
        this.basicAttack = basicAttack;
        this.attack = attack;
        this.defense = defense;
        this.critical = critical;
        this.multiplier = multiplier;
        this.triggerEffects = triggerEffects;
    }

    public LivingEntity getAttacker() {
        return attacker;
    }

    public LivingEntity getVictim() {
        return victim;
    }

    /** 화살이나 삼지창 등에 맞았으면 그 투사체, 아니면 null. */
    public Projectile getProjectile() {
        return projectile;
    }

    /** 물리나 마법. */
    public DamageKind getKind() {
        return kind;
    }

    /** 무기나 투사체의 기본 공격이면 true. 스킬, 광역 피해, 지속 피해는 false. 무기 인챈트는 이 값이 true일 때만 발동한다. */
    public boolean isBasicAttack() {
        return basicAttack;
    }

    /** 계수까지 곱한 공격력. */
    public double getAttack() {
        return attack;
    }

    public void setAttack(double attack) {
        this.attack = attack;
    }

    /** 방어 관통을 뺀 방어력. */
    public double getDefense() {
        return defense;
    }

    public void setDefense(double defense) {
        this.defense = defense;
    }

    public boolean isCritical() {
        return critical;
    }

    public void setCritical(boolean critical) {
        this.critical = critical;
    }

    /** 버프, 저항, 방패, PvP까지 곱한 최종 배율. */
    public double getMultiplier() {
        return multiplier;
    }

    public void setMultiplier(double multiplier) {
        this.multiplier = multiplier;
    }

    /** false면 지속 피해나 추가 피해다. 여기서 또 추가 효과를 발동하면 안 된다. */
    public boolean isTriggerEffects() {
        return triggerEffects;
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
