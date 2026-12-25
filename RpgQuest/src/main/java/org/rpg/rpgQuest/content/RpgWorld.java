package org.rpg.rpgQuest.content;

import org.bukkit.Material;
import org.rpg.rpgCore.api.RewardSet;

import java.util.List;

/**
 * 이야기 속의 세계.
 *
 * @param levels       화면에 보여 줄 레벨. 없으면 빈 글자
 * @param open         처음부터 열려 있는지
 * @param ember        불씨가 있는지
 * @param areas        이 세계의 구역. 아직 정하지 않았으면 비어 있다
 * @param arrival      포털로 도착하는 곳. 아직 정하지 않았으면 null
 * @param needMonsters 완성하려면 모든 몬스터를 잡아야 하는지
 * @param needBoss     완성하려면 보스를 잡아야 하는지
 */
public record RpgWorld(String id, String name, Material icon, String levels, boolean open, boolean ember, List<Area> areas, Spot arrival,
                       boolean needMonsters, boolean needBoss, RewardSet completeRewards) {
}
