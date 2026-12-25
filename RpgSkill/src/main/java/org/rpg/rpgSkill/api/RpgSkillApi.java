package org.rpg.rpgSkill.api;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Set;
import java.util.function.BiPredicate;

/**
 * 다른 플러그인이 쓰는 창구. {@code Bukkit.getServicesManager().load(RpgSkillApi.class)}로 얻는다.
 * 모든 메서드는 메인 스레드에서만 부른다.
 */
public interface RpgSkillApi {

    Set<String> getSkillIds();

    /** 지금 쓸 수 있는 스킬이면 true. 직업 스킬은 그 직업일 때만 true다. */
    boolean hasSkill(Player player, String skillId);

    /** 쓸 수 없는 스킬이면 0. */
    int getSkillLevel(Player player, String skillId);

    /** 스킬을 배우게 한다. 이미 배웠거나 없는 스킬이면 false. */
    boolean grantSkill(Player player, String skillId);

    /** 배운 스킬과 찍은 포인트를 지운다. 배우지 않았으면 false. */
    boolean revokeSkill(Player player, String skillId);

    /** 지금 스킬 레벨로 한 번 더 시전한다. 재사용 대기를 확인하지도, 시작하지도 않는다. */
    boolean castFree(Player player, String skillId);

    /** 남은 재사용 대기(초). 없으면 0. */
    double getCooldown(Player player, String skillId);

    void reduceCooldown(Player player, String skillId, double seconds);

    /** 1번 칸의 아이템으로 스킬을 쓸 수 있는지 판정한다. null이면 설정의 기본 무기 목록을 쓴다. */
    void setWeaponCheck(BiPredicate<Player, ItemStack> check);

    /** 뒤의 유저가 앞의 유저의 회복과 버프를 받을 동료인지 판정한다. null이면 모든 유저가 동료다. */
    void setAllyCheck(BiPredicate<Player, Player> check);
}
