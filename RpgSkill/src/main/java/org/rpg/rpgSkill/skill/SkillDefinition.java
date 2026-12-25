package org.rpg.rpgSkill.skill;

import org.bukkit.Material;
import org.rpg.rpgStat.api.DamageKind;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 설정 파일에 적힌 스킬 하나.
 *
 * @param level          배울 수 있는 유저 레벨. 1이면 제한이 없다
 * @param conditions     가지고 있을 수 있는 조건. 직업 스킬의 직업과 단계가 여기에 들어간다
 * @param castConditions 시전할 때만 확인하는 조건
 * @param auto           조건을 채우면 저절로 배우는지. 아니면 스킬북이나 보상으로 배운다
 * @param source         잠겨 있을 때 보여 줄 배우는 방법
 * @param kind           피해 종류. null이면 공격력과 마법 공격력 중 높은 쪽
 * @param target         시전하려면 필요한 대상. 없으면 null
 * @param mythic         시전할 MythicMobs 스킬. 패시브에 없으면 null
 * @param ignoreSilence  침묵 중에도 쓸 수 있는지
 * @param heal           체력을 채우는 스킬인지. 치유 스킬에만 붙는 장비 효과가 확인한다
 */
public record SkillDefinition(String id, String name, SkillCategory category, SkillType type, Material icon,
                              List<String> description, int level, List<Map<?, ?>> conditions, List<Map<?, ?>> castConditions,
                              boolean auto, String source, int maxLevel, DamageKind kind, LevelValue cooldown,
                              TargetRule target, Map<String, LevelValue> values, String mythic, boolean ignoreSilence,
                              boolean heal, List<PassiveEffect> effects) {

    /** 적지 않아도 모든 스킬에 있는 수치. 스킬이 거는 RpgStat 효과의 단계다. */
    static final String TIER = "tier";
    /** 공격 스킬이 주는 피해(%). 여러 번 때리는 스킬은 모두 더한 값이다. */
    private static final String DAMAGE = "damage";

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

    /** 그 레벨에서 주는 피해(%). 피해를 주지 않는 스킬이면 0. */
    public double damagePercent(int level) {
        LevelValue damage = values.get(DAMAGE);
        return damage == null ? 0 : damage.at(level);
    }

    /** 설명의 {이름}을 그 레벨의 수치로 바꾼다. 단계는 I, II, III으로 적는다. */
    public List<String> describe(int level) {
        return description.stream().map(line -> {
            String result = line;
            for (Map.Entry<String, LevelValue> value : values.entrySet()) {
                double number = value.getValue().at(level);
                result = result.replace("{" + value.getKey() + "}", value.getKey().equals(TIER) ? "I".repeat((int) number) : format(number));
            }
            return result;
        }).toList();
    }

    /** 설명의 줄마다 다음에 달라지는 레벨과 내용. 단계처럼 몇 레벨마다 오르는 수치도 미리 알 수 있게 한다. */
    public List<String> upcoming(int level) {
        List<String> now = describe(level);
        List<String> result = new ArrayList<>();
        for (int line = 0; line < now.size(); line++) {
            for (int next = level + 1; next <= maxLevel; next++) {
                String changed = describe(next).get(line);
                if (changed.equals(now.get(line))) continue;
                result.add(next + "레벨: " + changed);
                break;
            }
        }
        return result;
    }

    /** 소수점 아래는 필요할 때 한 자리만 보여 준다. */
    public static String format(double number) {
        double rounded = Math.round(number * 10) / 10.0;
        return rounded == Math.rint(rounded) ? String.valueOf((long) rounded) : String.valueOf(rounded);
    }
}
