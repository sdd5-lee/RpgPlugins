package org.rpg.rpgDungeon.run;

import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** 던전에서 차례로 해내야 하는 것 하나. 무리, 보스, 퍼즐이 있다. */
public interface Stage {

    /** 시작할 수 없으면 false. 이유는 로그에 남긴다. */
    boolean start();

    /** 매 틱 부른다. 해냈으면 true. */
    boolean tick();

    /** 끝났거나 실패했을 때 놓아 둔 것을 치운다. 몬스터는 던전이 치운다. */
    void stop();

    /** 블록을 눌렀을 때. 이 단계의 장치였으면 true. */
    default boolean click(Player player, Block block) {
        return false;
    }

    /** 엔티티를 눌렀을 때. 이 단계의 물건이었으면 true. */
    default boolean touch(Player player, Entity entity) {
        return false;
    }

    /** 이 던전의 몬스터가 죽었을 때. */
    default void died(LivingEntity entity) {
    }

    /** 몬스터가 받을 피해. 줄이거나 막을 때 바꾼다. */
    default double limitDamage(LivingEntity victim, double damage) {
        return damage;
    }

    /** 몬스터가 받는 피해에 곱하는 값. */
    default double damageTaken(LivingEntity victim) {
        return 1;
    }

    /** 이 몬스터의 기본 공격을 막을지. 패턴으로만 때리는 보스가 쓴다. */
    default boolean blocksBasicAttack(Entity attacker) {
        return false;
    }

    /** 지금 주고 있는 피해의 이름. 예: "린드부름의 꼬리 쓸기". 패턴이 아니면 null. */
    default String striking() {
        return null;
    }

    /** 지금 하는 기믹을 끝낸다. 하고 있지 않으면 false. 관리자가 시험할 때 쓴다. */
    default boolean finishGimmick(boolean success) {
        return false;
    }

    /** 보스의 체력을 바꾼다. 보스가 없으면 false. 관리자가 시험할 때 쓴다. */
    default boolean setHealth(double percent) {
        return false;
    }
}
