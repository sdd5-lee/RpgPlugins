package org.rpg.rpgMob.api;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.Set;

/**
 * 다른 플러그인이 쓰는 창구. {@code Bukkit.getServicesManager().load(RpgMobApi.class)}로 얻는다.
 * 모든 메서드는 메인 스레드에서만 부른다.
 */
public interface RpgMobApi {

    /** 보스 패턴의 이펙트로 쓰는 MythicMobs 스킬의 이름 앞부분. */
    String BOSS_EFFECT = "RPGBOSS_";

    /** RPG 몬스터가 아니면 null. */
    MobView getMob(Entity entity);

    /** 등록한 몬스터의 이름 전체. */
    Set<String> getMobIds();

    /**
     * 몬스터를 부른다. 돌려준 순간 스탯과 체력이 모두 정해져 있다. 몬스터 수의 한도와 상관없이 나온다.
     *
     * @return MythicMobs가 부르지 못했으면 null. 예: 다른 플러그인이 막음
     * @throws IllegalArgumentException 등록하지 않은 몬스터면
     */
    LivingEntity spawn(String id, Location location, int level, SpawnOptions options);

    // ---- 경험치 ----

    /** 레벨 차이와 상관없이 정한 만큼 준다. 필요하면 레벨이 오른다. */
    void addExp(Player player, long amount);

    long getExp(Player player);

    /** 다음 레벨까지 필요한 전체 경험치. 더 오를 수 없으면 0. */
    long getNeededExp(Player player);

    // ---- 사냥터 ----

    /** 그 위치의 사냥터 이름. 없으면 null. */
    String getGround(Location location);

    /** 자리를 비워 보상을 받을 수 없는 상태인지. */
    boolean isIdle(Player player);

    // ---- 이펙트 ----

    /** MythicMobs에 있는 스킬의 이름 전체. */
    Set<String> getSkillNames();

    /**
     * MythicMobs 스킬로 이펙트를 보여 준다. 스킬 안의 {@code rpgfx} 부품은 이 자리의 모양과 크기를 따라 그린다.
     *
     * @return 없는 이름이면 false
     */
    boolean playEffect(LivingEntity caster, String skill, EffectArea area);

    /**
     * 바닥을 칠해서 자리를 보여 준다.
     *
     * @param area {@code ticks}가 0보다 크면 그동안 가운데에서부터 차오른다
     */
    FloorMark markFloor(EffectArea area, Color color);
}
