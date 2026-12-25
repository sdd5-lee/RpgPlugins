package org.rpg.rpgQuest.content;

/** 발견할 수 있는 장소. @param at 아직 정하지 않았으면 null */
public record Place(String id, String name, Spot at) {
}
