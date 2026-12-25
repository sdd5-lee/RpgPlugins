package org.rpg.rpgQuest.content;

import org.bukkit.Material;

import java.util.List;

/** 도감의 묶음. @param world 세계 완성을 셀 때 이 묶음을 쓰는 세계. 없으면 null */
public record CodexGroup(String id, String name, Material icon, String world, List<Stage> stages) {
}
