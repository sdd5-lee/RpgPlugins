package org.rpg.rpgQuest.content;

import org.bukkit.Material;

import java.util.List;
import java.util.Set;

/**
 * 유저가 한 편이 될 수 있는 종족.
 *
 * @param mobs 이 종족의 몬스터. 한 편이 되면 서로 싸우지 않는다
 * @param boss 이 종족의 왕. 없으면 null
 */
public record Faction(String id, String name, Material icon, List<String> description, Set<String> mobs, String boss) {
}
