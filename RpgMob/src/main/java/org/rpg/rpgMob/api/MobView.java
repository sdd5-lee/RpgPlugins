package org.rpg.rpgMob.api;

/**
 * RPG 몬스터 한 마리의 정보.
 *
 * @param id     MythicMobs의 이름이자 mobs 폴더에 적은 이름
 * @param elite  정예인지
 * @param ground 태어난 사냥터의 이름. 사냥터 밖에서 태어났으면 null
 */
public record MobView(String id, int level, boolean elite, String ground) {
}
