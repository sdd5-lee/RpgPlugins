package org.rpg.rpgSkill.cast;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/** 스킬의 효과를 계산할 때 물어보는 패시브. */
public interface Passives {

    /** 이 유저가 대상에게 주는 회복량의 증가(%). */
    double healBonus(Player healer, LivingEntity target);

    /** 스킬 한 번이 적을 몇 명 맞혔는지 알린다. */
    void onMultiHit(SkillCast cast, int victims);
}
