package org.rpg.rpgStat.api;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;

import java.util.Collection;
import java.util.List;

/**
 * 다른 플러그인이 쓰는 창구. {@code Bukkit.getServicesManager().load(RpgStatApi.class)}로 얻는다.
 * 모든 메서드는 메인 스레드에서만 부른다.
 */
public interface RpgStatApi {

    // ---- 스탯 ----

    StatSnapshot getStats(LivingEntity entity);

    /** 같은 출처의 이전 값을 통째로 바꾼다. 출처는 "rpgitem:helmet"처럼 플러그인 이름을 붙인다. */
    void setSource(LivingEntity entity, String source, Collection<StatModifier> modifiers);

    void removeSource(LivingEntity entity, String source);

    void registerMobProvider(MobStatProvider provider);

    void unregisterMobProvider(MobStatProvider provider);

    /** 몬스터의 레벨 등이 바뀌었을 때 스탯을 다시 묻게 한다. */
    void refreshMob(LivingEntity entity);

    // ---- 레벨과 포인트 ----

    int getLevel(Player player);

    /** 1부터 일반 최고 레벨까지 정할 수 있다. 초월 레벨은 {@link #ascend}로만 올라간다. */
    void setLevel(Player player, int level);

    /** 일반 최고 레벨인 유저를 초월 레벨로 올린다. 조건이 안 맞으면 false. */
    boolean ascend(Player player);

    int getPoints(Player player, GeneralStat stat);

    int getAvailablePoints(Player player);

    /** 포인트가 부족하면 아무것도 하지 않고 false. */
    boolean addPoints(Player player, GeneralStat stat, int amount);

    /** 찍은 포인트를 되돌린다. 실제로 되돌린 수를 돌려준다. */
    int refundPoints(Player player, GeneralStat stat, int amount);

    /** 찍은 포인트를 모두 되돌린다. 되돌린 수를 돌려준다. */
    int resetPoints(Player player);

    // ---- 효과 ----

    /**
     * 버프나 디버프를 건다.
     *
     * @param tier   1부터 3
     * @param ticks  0 이하면 효과의 기본 시간
     * @param source 건 대상. 없으면 null
     * @return 면역이거나 더 강한 단계가 걸려 있어서 적용되지 않으면 false
     */
    boolean applyBuff(LivingEntity target, String buffId, int tier, int ticks, LivingEntity source);

    boolean removeBuff(LivingEntity target, String buffId);

    List<BuffView> getBuffs(LivingEntity target);

    /** 침묵이나 기절 상태면 false. 스킬을 쓰기 전에 확인한다. */
    boolean canUseSkill(LivingEntity entity);

    // ---- 피해와 회복 ----

    /** 공격자의 스탯으로 피해를 준다. 무적 시간의 영향을 받지 않는다. 적용되지 않으면 false. */
    boolean dealDamage(LivingEntity attacker, LivingEntity target, DamageRequest request);

    /** 유저가 쏜 투사체의 공격력. 쏜 순간의 스탯과 활을 당긴 정도가 들어 있다. 알 수 없으면 0. */
    double getShotAttack(Projectile projectile);

    /** 치유감소를 반영해 회복한다. 실제 회복량을 돌려준다. */
    double heal(LivingEntity target, double amount);
}
