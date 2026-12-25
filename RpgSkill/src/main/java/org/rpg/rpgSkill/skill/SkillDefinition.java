package org.rpg.rpgSkill.skill;

import org.bukkit.Material;
import org.rpg.rpgStat.api.DamageKind;

import java.util.List;
import java.util.Map;

/**
 * 설정 파일에 적힌 스킬 하나.
 *
 * @param conditions     가지고 있을 수 있는 조건. 직업 스킬의 직업과 단계가 여기에 들어간다
 * @param castConditions 시전할 때만 확인하는 조건
 * @param auto           조건을 채우면 저절로 배우는지. 아니면 스킬북이나 보상으로 배운다
 * @param source         잠겨 있을 때 보여 줄 배우는 방법
 * @param kind           피해 종류. null이면 공격력과 마법 공격력 중 높은 쪽
 * @param target         시전하려면 필요한 대상. 없으면 null
 * @param mythic         시전할 MythicMobs 스킬. 패시브에 없으면 null
 * @param ignoreSilence  침묵 중에도 쓸 수 있는지
 */
public record SkillDefinition(String id, String name, SkillCategory category, SkillType type, Material icon,
                              List<String> description, List<Map<?, ?>> conditions, List<Map<?, ?>> castConditions,
                              boolean auto, String source, int maxLevel, DamageKind kind, LevelValue cooldown,
                              TargetRule target, Map<String, LevelValue> values, String mythic, boolean ignoreSilence,
                              List<PassiveEffect> effects) {

    /**
     * @param ally true면 동료, false면 적
     * @param self 바라보는 동료가 없을 때 자신에게 쓰는지
     */
    public record TargetRule(boolean ally, double range, boolean self) {
    }

    public boolean passive() {
        return type == SkillType.PASSIVE;
    }

    /** 숫자를 그대로 적었으면 그 숫자, 이름이면 스킬 레벨에 맞는 수치. 둘 다 아니면 예외. */
    public double value(String nameOrNumber, int level) {
        LevelValue value = values.get(nameOrNumber);
        return value != null ? value.at(level) : Double.parseDouble(nameOrNumber);
    }

    /** 설명의 {이름}을 그 레벨의 수치로 바꾼다. */
    public List<String> describe(int level) {
        return description.stream().map(line -> {
            String result = line;
            for (Map.Entry<String, LevelValue> value : values.entrySet()) {
                result = result.replace("{" + value.getKey() + "}", format(value.getValue().at(level)));
            }
            return result;
        }).toList();
    }

    /** 소수점 아래는 필요할 때 한 자리만 보여 준다. */
    public static String format(double number) {
        double rounded = Math.round(number * 10) / 10.0;
        return rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded);
    }
}
