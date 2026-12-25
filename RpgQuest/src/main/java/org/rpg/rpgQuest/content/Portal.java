package org.rpg.rpgQuest.content;

/** 다른 세계로 가는 포털. @param to 갈 세계의 이름 @param at 아직 정하지 않았으면 null */
public record Portal(String id, String to, Spot at) {
}
