package org.rpg.rpgStat.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** 피해가 확정된 뒤에 불린다. 상태 이상이나 광역 피해 같은 추가 효과는 여기서 처리한다. */
public class RpgDamageAppliedEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final LivingEntity attacker;
    private final LivingEntity victim;
    private final Projectile projectile;
    private final DamageKind kind;
    private final boolean basicAttack;
    private final double attack;
    private final double damage;
    private final boolean critical;
    private final boolean triggerEffects;
    private final boolean melee;

    public RpgDamageAppliedEvent(LivingEntity attacker, LivingEntity victim, Projectile projectile, DamageKind kind,
                          boolean basicAttack, double attack,
                                 double damage, boolean critical, boolean triggerEffects) {
        this(attacker, victim, projectile, kind, basicAttack, attack, damage, critical, triggerEffects, basicAttack && projectile == null);
    }

    public RpgDamageAppliedEvent(LivingEntity attacker, LivingEntity victim, Projectile projectile, DamageKind kind,
                                 boolean basicAttack, double attack,
                                 double damage, boolean critical, boolean triggerEffects, boolean melee) {
        this.melee = melee;
        this.attacker = attacker;
        this.victim = victim;
        this.projectile = projectile;
        this.kind = kind;
        this.basicAttack = basicAttack;
        this.attack = attack;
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

    /** 무기로 직접 때린 기본 공격이면 true. 화살과 지팡이의 마법 구슬은 false. */
    public boolean isMelee() {
        return melee;
    }

    /** 방어력과 치명타를 적용하기 전의 공격력. 광역 피해를 이 공격에 비례하게 할 때 쓴다. */
    public double getAttack() {
        return attack;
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
