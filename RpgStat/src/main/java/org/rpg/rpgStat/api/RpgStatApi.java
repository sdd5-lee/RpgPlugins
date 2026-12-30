package org.rpg.rpgStat.api;

import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.util.BoundingBox;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 다른 플러그인이 쓰는 창구. {@code Bukkit.getServicesManager().load(RpgStatApi.class)}로 얻는다.
 * 모든 메서드는 메인 스레드에서만 부른다.
 */
public interface RpgStatApi {

    /** 무기의 기본 공격 종류를 적는 PDC 키. 값은 {@link DamageKind#id()}. */
    NamespacedKey DAMAGE_KIND_KEY = new NamespacedKey("rpgstat", "damage_kind");

    /** 바닐라의 검이 아니어도 휩쓸기를 하는 무기에 적는 PDC 키. 값은 BOOLEAN. */
    NamespacedKey SWEEP_KEY = new NamespacedKey("rpgstat", "sweep");

    // ---- 스탯 ----

    StatSnapshot getStats(LivingEntity entity);

    /** 같은 출처의 이전 값을 통째로 바꾼다. 출처는 "rpgitem:helmet"처럼 플러그인 이름을 붙인다. */
    void setSource(LivingEntity entity, String source, Collection<StatModifier> modifiers);

    void removeSource(LivingEntity entity, String source);

    void registerMobProvider(MobStatProvider provider);

    void unregisterMobProvider(MobStatProvider provider);

    /** 몬스터의 레벨 등이 바뀌었을 때 스탯을 다시 묻게 한다. */
    void refreshMob(LivingEntity entity);

    /** 스탯을 1포인트 찍을 때 오르는 세부 스탯. 직업 보너스는 빠져 있다. */
    Map<DetailStat, Double> getPerPoint(GeneralStat stat);

    /** 스탯 창에 추천 스탯을 보여 줄 쪽을 정한다. null이면 추천하지 않는다. */
    void setAdvisor(StatAdvisor advisor);

    // ---- 레벨과 포인트 ----

    int getLevel(Player player);

    /** 1부터 일반 최고 레벨까지 정할 수 있다. 초월 레벨은 {@link #ascend}로만 올라간다. */
    void setLevel(Player player, int level);

    /** 일반 최고 레벨인 유저를 초월 레벨로 올린다. 조건이 안 맞으면 false. */
    boolean ascend(Player player);

    int getPoints(Player player, GeneralStat stat);

    int getAvailablePoints(Player player);

    /** 일반 스탯 하나에 찍을 수 있는 최대 포인트. */
    int getStatCap();

    /** 포인트가 부족하거나 스탯의 상한을 넘으면 아무것도 하지 않고 false. */
    boolean addPoints(Player player, GeneralStat stat, int amount);

    /** 찍은 포인트를 되돌린다. 실제로 되돌린 수를 돌려준다. */
    int refundPoints(Player player, GeneralStat stat, int amount);

    /** 찍은 포인트를 모두 되돌린다. 되돌린 수를 돌려준다. */
    int resetPoints(Player player);

    /**
     * 레벨업 말고 다른 곳에서 얻는 포인트를 준다. 받는 즉시 저장한다.
     *
     * @param source 받은 곳의 이름. 예: "rpgdungeon:first-clear:lindwurm"
     * @return 같은 출처에서 이미 받았으면 아무것도 하지 않고 false
     */
    boolean grantPoints(Player player, String source, int amount);

    boolean hasGrant(Player player, String source);

    // ---- 효과 ----

    /** 쓸 수 있는 효과의 id와 이름. */
    Map<String, String> getBuffNames();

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

    /** 보호막이 앞으로 대신 받을 수 있는 피해. 보호막이 없으면 0. */
    double getShield(LivingEntity target);

    /** 침묵이나 기절 상태면 false. 스킬을 쓰기 전에 확인한다. */
    boolean canUseSkill(LivingEntity entity);

    /** 침묵이나 기절, 또는 이 스킬을 막는 보스전 디버프가 있으면 false. */
    boolean canUseSkill(LivingEntity entity, String skillId);

    /** 기절처럼 공격할 수 없는 상태면 false. */
    boolean canAttack(LivingEntity entity);

    /** 귀환권 같은 이동 수단을 쓸 수 없는 상태면 false. */
    boolean canTravel(LivingEntity entity);

    /**
     * 보스전 디버프의 지속 피해를 받지 않는 구역을 정한다. null이면 구역을 없앤다.
     * 구역이 없으면 지속 피해를 주지 않는다. 저장하지 않으므로 다시 접속하면 다시 정해야 한다.
     */
    void setSafeArea(Player player, BoundingBox area);

    // ---- 피해와 회복 ----

    /** 공격자의 스탯으로 피해를 준다. 무적 시간의 영향을 받지 않는다. 적용되지 않으면 false. */
    boolean dealDamage(LivingEntity attacker, LivingEntity target, DamageRequest request);

    /**
     * {@link #dealDamage}로 줄 피해를 미리 계산한다. 공격자의 지금 스탯과 버프까지 넣고, 대상의 방어력과 효과는 뺀 값이다.
     *
     * @param critical 치명타가 났을 때의 피해를 구할지
     */
    double estimateDamage(LivingEntity attacker, DamageRequest request, boolean critical);

    /** 유저가 쏜 투사체의 공격력. 쏜 순간의 스탯과 활을 당긴 정도가 들어 있다. 알 수 없으면 0. */
    double getShotAttack(Projectile projectile);

    /** 치유감소를 반영해 회복한다. 실제 회복량을 돌려준다. */
    double heal(LivingEntity target, double amount);

    /** {@link #heal(LivingEntity, double)}과 같고, 실제로 회복하면 {@link RpgHealEvent}를 부른다. */
    double heal(LivingEntity healer, LivingEntity target, double amount);

    // ---- 설정 ----

    /**
     * config.yml의 내용을 읽고 검사한다. 게임 안의 설정 창이 쓴다.
     *
     * @param problems 잘못 적힌 값의 설명을 받는다. 그 값은 빼거나 기본값을 쓴다
     * @return 실행하면 읽은 값을 접속한 유저와 몬스터에게 바로 적용한다
     */
    Runnable readConfig(ConfigurationSection yaml, Consumer<String> problems);
}
