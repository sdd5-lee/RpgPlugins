package org.rpg.rpgStat.buff;

import org.rpg.rpgStat.api.Stat;
import org.rpg.rpgStat.api.StatModifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 설정 파일에 적힌 효과 하나. 배열은 모두 단계(I, II, III) 순서다. */
public record BuffDefinition(String id, String name, boolean harmful, Set<String> tags, double[] duration,
                             List<StatEntry> stats, Periodic periodic, double[] damageDealt, double[] damageTaken,
                             double[] reflect, double[] healingReceived, double[] shield, Set<Restriction> restrictions) {

    public static final int MAX_TIER = 3;
    /** 이 분류의 효과는 풀린 뒤 잠시 다시 걸리지 않는다. */
    public static final String TAG_CONTROL = "control";

    public enum Restriction { MOVE, ATTACK, SKILL }

    public record StatEntry(Stat stat, StatModifier.Type type, double[] amount) {
    }

    /** 주기적으로 주는 피해나 회복. */
    public record Periodic(int intervalTicks, double[] damage, double[] heal, double movingMultiplier) {
    }

    public List<StatModifier> modifiers(int tier) {
        List<StatModifier> result = new ArrayList<>();
        for (StatEntry entry : stats) result.add(new StatModifier(entry.stat(), entry.type(), at(entry.amount(), tier)));
        return result;
    }

    public int defaultTicks(int tier) {
        return (int) Math.round(at(duration, tier) * 20);
    }

    public static double at(double[] values, int tier) {
        return values[tier - 1];
    }
}
