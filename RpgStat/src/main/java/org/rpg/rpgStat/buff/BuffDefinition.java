package org.rpg.rpgStat.buff;

import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.Stat;
import org.rpg.rpgStat.api.StatModifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 설정 파일에 적힌 효과 하나. 배열은 모두 단계(I, II, III) 순서다. */
public record BuffDefinition(String id, String name, boolean harmful, Set<String> tags, double[] duration,
                             List<StatEntry> stats, Periodic periodic, double[] damageDealt, double[] damageTaken,
                             double[] reflect, double[] healingReceived, double[] shield, Set<Restriction> restrictions,
                             boolean playersOnly, BossRules bossRules) {

    public static final int MAX_TIER = 3;
    /** 이 분류의 효과는 풀린 뒤 잠시 다시 걸리지 않는다. */
    public static final String TAG_CONTROL = "control";

    public enum Restriction { MOVE, ATTACK, SKILL, TRAVEL }

    /**
     * 보스전 디버프에 쓰는 부품.
     *
     * @param persistent        풀어 줄 때까지 유지한다. 죽음, 재접속, 상태 저항의 영향을 받지 않는다
     * @param description       걸릴 때 유저에게 보여 줄 제한 내용
     * @param consumableHealing 물약과 음식의 회복량 변화(%)
     * @param potionLimit       쓸 수 있는 물약 수. 제한이 없으면 null
     * @param darkness          먼 곳이 어두워지는지
     * @param outsideDamage     정한 구역 밖에서 1초마다 받는 피해(최대 체력의 %)
     * @param blockedSkills     쓸 수 없는 스킬 id
     */
    public record BossRules(boolean persistent, String description, double[] consumableHealing, double[] potionLimit,
                            boolean darkness, double[] outsideDamage, Set<String> blockedSkills) {
    }

    public record StatEntry(Stat stat, StatModifier.Type type, double[] amount) {
    }

    /** 주기적으로 주는 피해나 회복. */
    public record Periodic(int intervalTicks, DamageKind kind, double[] damage, double[] heal, double movingMultiplier) {
    }

    public List<StatModifier> modifiers(int tier) {
        List<StatModifier> result = new ArrayList<>();
        for (StatEntry entry : stats) result.add(new StatModifier(entry.stat(), entry.type(), at(entry.amount(), tier)));
        return result;
    }

    public int defaultTicks(int tier) {
        return (int) Math.round(at(duration, tier) * 20);
    }

    /** 명령어에 쓰는 이름. 띄어쓰기가 없다. */
    public String commandName() {
        return name.replace(" ", "");
    }

    public boolean persistent() {
        return bossRules.persistent();
    }

    /** 쓸 수 있는 물약 수. 제한이 없으면 -1. */
    public int potionLimit(int tier) {
        return bossRules.potionLimit() == null ? -1 : (int) at(bossRules.potionLimit(), tier);
    }

    public static double at(double[] values, int tier) {
        return values[tier - 1];
    }
}
