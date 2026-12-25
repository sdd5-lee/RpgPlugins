package org.rpg.rpgItem.content;

import java.util.Set;

/**
 * 등급마다 다른 규칙.
 *
 * @param forges 이 등급의 장비를 만들 수 있는 대장간
 */
public record GradeRule(String name, String color, int options, double optionMultiplier, int runeSlots, Set<String> forges,
                        double dismantleMoney, double dismantleMoneyPerLevel) {

    /** 분해하면 받는 돈. */
    public long money(int itemLevel) {
        return Math.max(0, Math.round(dismantleMoney + dismantleMoneyPerLevel * itemLevel));
    }
}
