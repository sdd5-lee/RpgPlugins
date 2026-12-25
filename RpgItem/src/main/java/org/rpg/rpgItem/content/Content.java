package org.rpg.rpgItem.content;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgItem.api.Grade;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 설정 파일에서 읽은 내용 전체. 만든 뒤에는 바뀌지 않고, 다시 읽으면 통째로 교체한다.
 *
 * @param dismantleRecipeRate 분해할 때 레시피 재료에서 돌려주는 비율(0~1)
 * @param clickRange          우클릭과 좌클릭으로 발동하는 능력이 바라보는 대상을 찾는 거리
 * @param logCommands         장비가 실행한 명령어를 로그에 남길지
 */
public record Content(Map<Grade, GradeRule> grades, Map<String, WeaponType> weaponTypes, Map<String, Forge> forges,
                      Map<String, OptionDef> options, Map<String, EffectDef> effects, Map<String, ItemDef> items,
                      double optionRollMin, double rangedMeleeMultiplier, int shardExchangeAmount,
                      double dismantleRecipeRate, double clickRange, boolean logCommands, EditSource editing) {

    /** 장비 하나를 넣거나 바꾼 새 내용. equipment가 null이면 뺀다. */
    public Content withEquipment(String id, ItemDef.Equipment equipment, ConfigurationSection source) {
        Map<String, ItemDef> newItems = new LinkedHashMap<>(items);
        Map<String, ConfigurationSection> sources = new LinkedHashMap<>(editing.equipment());
        if (equipment == null) {
            newItems.remove(id);
            sources.remove(id);
        } else {
            newItems.put(id, equipment);
            sources.put(id, source);
        }
        return new Content(grades, weaponTypes, forges, options, effects, newItems, optionRollMin, rangedMeleeMultiplier,
                shardExchangeAmount, dismantleRecipeRate, clickRange, logCommands,
                new EditSource(sources, editing.effects(), editing.files(), editing.parser()));
    }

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
