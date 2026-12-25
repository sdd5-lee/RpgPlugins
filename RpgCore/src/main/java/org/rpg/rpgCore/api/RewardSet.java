package org.rpg.rpgCore.api;

import java.util.List;

/** 함께 주는 보상들. */
public record RewardSet(List<Reward> rewards) {

    public RewardSet {
        rewards = List.copyOf(rewards);
    }

    public boolean needsSource() {
        return rewards.stream().anyMatch(Reward::needsSource);
    }
}
