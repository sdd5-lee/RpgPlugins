package org.rpg.rpgQuest.content;

import org.bukkit.Material;
import org.rpg.rpgCore.api.ConditionSet;

/**
 * 인물이 보내 주는 곳.
 *
 * @param conditions 만족하는 유저만 갈 수 있다
 */
public record Warp(String name, Material icon, Spot at, ConditionSet conditions) {
}
