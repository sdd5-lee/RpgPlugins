package org.rpg.rpgStat.api;

import org.bukkit.entity.LivingEntity;

/** 몬스터의 스탯을 알려 주는 플러그인이 구현한다. 처음 필요할 때 한 번 묻고 기억한다. */
@FunctionalInterface
public interface MobStatProvider {

    /** 자기가 관리하는 몬스터가 아니면 null. */
    MobProfile getProfile(LivingEntity entity);
}
