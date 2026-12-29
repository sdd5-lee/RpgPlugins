package org.rpg.rpgClass.core;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.GeneralStat;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * classes.yml의 직업 하나.
 *
 * @param titles         1단계부터의 이름. 단계보다 모자라면 마지막 이름을 쓴다
 * @param bonus          특화 스탯 1포인트당 오르는 세부 스탯
 * @param next           특화 스탯 다음으로 추천할 스탯
 * @param weaponTypes    RpgItem의 무기 종류
 * @param vanillaWeapons RpgItem 장비가 아닌 무기의 재료 이름. *로 시작하면 뒷부분만 본다
 * @param firstRewards   처음 골랐을 때 줄 RpgCore 보상. RpgItem 무기는 얻기권으로 다시 받는다. 다른 모듈이 켜진 뒤에 읽는다
 */
public record ClassDefinition(String id, List<String> titles, Material icon, List<String> description, String damage,
                              GeneralStat stat, GeneralStat next, Map<DetailStat, Double> bonus, String weaponName, Set<String> weaponTypes,
                              List<String> vanillaWeapons, List<Map<?, ?>> firstRewards) {

    /** 찍기를 추천하는 순서. */
    public List<GeneralStat> recommended() {
        return stat == next ? List.of(stat) : List.of(stat, next);
    }

    public String name() {
        return titles.getFirst();
    }

    public String title(int stage) {
        return titles.get(Math.min(stage, titles.size()) - 1);
    }

    /** @param type RpgItem의 무기 종류. RpgItem 무기가 아니면 null */
    boolean canUse(String type, ItemStack item) {
        if (type != null) return weaponTypes.contains(type);
        String material = item.getType().name();
        return vanillaWeapons.stream().anyMatch(pattern -> pattern.startsWith("*")
                ? material.endsWith(pattern.substring(1)) : material.equals(pattern));
    }
}
