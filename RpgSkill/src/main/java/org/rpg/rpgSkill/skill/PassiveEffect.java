package org.rpg.rpgSkill.skill;

import org.rpg.rpgStat.api.Stat;
import org.rpg.rpgStat.api.StatModifier;

/**
 * 패시브의 효과 하나.
 *
 * @param kind   하는 일
 * @param when   {@link Kind#DAMAGE}의 조건, {@link Kind#TRIGGER}가 발동하는 때
 * @param value  수치의 이름. {@link SkillDefinition#value}로 읽는다
 * @param limit  조건의 기준값. 뜻은 종류마다 다르다
 * @param buff   {@link Kind#BUFF_TIME}이 늘리는 효과 id
 * @param stat   {@link Kind#STAT}이 바꾸는 스탯
 * @param type   {@link Kind#STAT}의 더하는 방식
 * @param chance 발동 확률(%)의 이름. null이면 항상
 * @param cooldown 발동 간격(초)의 이름. null이면 없음
 */
public record PassiveEffect(Kind kind, When when, String value, double limit, String buff, Stat stat,
                            StatModifier.Type type, String chance, String cooldown) {

    public enum Kind {
        /** 늘 붙는 스탯. */
        STAT("stat"),
        /** 조건이 맞으면 주는 피해 +value%. */
        DAMAGE("damage"),
        /** 자신이 주는 회복량 +value%. limit이 있으면 대상의 체력이 limit% 아래일 때만. */
        HEAL("heal"),
        /** 자신이 거는 buff의 시간 +value%. */
        BUFF_TIME("buff-time"),
        /** 반경 limit칸의 다른 동료가 받는 피해 -value%. 가장 큰 것 하나만 적용된다. */
        ALLY_GUARD("ally-guard"),
        /** 쓰러질 피해를 받으면 체력 1로 버틴다. */
        SURVIVE("survive"),
        /** 치명타가 나면 다른 스킬의 재사용 대기를 value초 줄인다. */
        CRIT_REFUND("crit-refund"),
        /** 스킬 하나가 적 limit명 이상을 맞히면 그 스킬의 재사용 대기를 value% 줄인다. */
        MULTI_REFUND("multi-refund"),
        /** 스킬을 쓰면 value% 확률로 재사용 대기가 바로 끝난다. limit초보다 긴 스킬은 제외. */
        RESET("reset"),
        /** 정한 때에 MythicMobs 스킬을 시전한다. */
        TRIGGER("trigger");

        private final String id;

        Kind(String id) {
            this.id = id;
        }

        static Kind find(String text) {
            for (Kind kind : values()) {
                if (kind.id.equalsIgnoreCase(text)) return kind;
            }
            return null;
        }
    }

    public enum When {
        // 피해 조건
        ALWAYS("always", Kind.DAMAGE),
        /** 대상의 체력이 limit% 아래. */
        TARGET_LOW("target-low", Kind.DAMAGE),
        /** 자신의 체력이 limit% 아래. */
        SELF_LOW("self-low", Kind.DAMAGE),
        /** 대상이 limit칸보다 멀리 있음. */
        FAR("far", Kind.DAMAGE),
        /** 대상에게 둔화나 속박이 걸려 있음. */
        SLOWED("slowed", Kind.DAMAGE),
        /** limit초 안에 다른 스킬로 같은 적을 맞힘. */
        CHAINED("chained", Kind.DAMAGE),
        /** 방패로 막고 limit초 안의 첫 공격. */
        AFTER_BLOCK("after-block", Kind.DAMAGE),

        // 발동하는 때
        BASIC_HIT("basic-hit", Kind.TRIGGER),
        SKILL_HIT("skill-hit", Kind.TRIGGER),
        CRIT("crit", Kind.TRIGGER),
        KILL("kill", Kind.TRIGGER),
        HURT("hurt", Kind.TRIGGER),
        SURVIVED("survived", Kind.TRIGGER),
        /** 맞아서 체력이 limit% 아래로 내려감. */
        LOW_HEALTH("low-health", Kind.TRIGGER);

        private final String id;
        private final Kind kind;

        When(String id, Kind kind) {
            this.id = id;
            this.kind = kind;
        }

        static When find(String text, Kind kind) {
            for (When when : values()) {
                if (when.kind == kind && when.id.equalsIgnoreCase(text)) return when;
            }
            return null;
        }
    }
}
