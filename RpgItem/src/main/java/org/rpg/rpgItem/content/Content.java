package org.rpg.rpgItem.content;

import org.rpg.rpgItem.api.Grade;

import java.util.List;
import java.util.Map;

/**
 * 설정 파일에서 읽은 내용 전체. 만든 뒤에는 바뀌지 않고, 다시 읽으면 통째로 교체한다.
 *
 * @param dismantleRecipeRate 분해할 때 레시피 재료에서 돌려주는 비율(0~1)
 */
public record Content(Map<Grade, GradeRule> grades, Map<String, WeaponType> weaponTypes, Map<String, Forge> forges,
                      Map<String, OptionDef> options, Map<String, EffectDef> effects, Map<String, ItemDef> items,
                      double optionRollMin, double rangedMeleeMultiplier, int shardExchangeAmount,
                      double dismantleRecipeRate) {

    /** 없으면 null. */
    public ItemDef item(String id) {
        return id == null ? null : items.get(id);
    }

    public GradeRule rule(Grade grade) {
        return grades.get(grade);
    }

    public List<OptionDef> optionsFor(EquipSlot slot, Grade grade) {
        return options.values().stream().filter(option -> option.allowed(slot, grade)).toList();
    }
}
