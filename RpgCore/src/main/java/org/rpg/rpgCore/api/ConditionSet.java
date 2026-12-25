package org.rpg.rpgCore.api;

import org.bukkit.entity.Player;

import java.util.List;

/** 모두 만족해야 하는 조건들. */
public record ConditionSet(List<Condition> conditions) {

    public ConditionSet {
        conditions = List.copyOf(conditions);
    }

    public boolean isMet(Player player) {
        return conditions.stream().allMatch(condition -> condition.test(player));
    }

    /** 만족하지 못한 조건의 설명. 모두 만족하면 비어 있다. */
    public List<String> unmet(Player player) {
        return conditions.stream().filter(condition -> !condition.test(player)).map(condition -> condition.describe(player)).toList();
    }
}
