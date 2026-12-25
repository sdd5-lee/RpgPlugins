package org.rpg.rpgItem.content;

import org.bukkit.Particle;
import org.rpg.rpgStat.api.DamageKind;

import java.util.List;

/**
 * 고유 효과. "언제"와 "무엇을"의 조합이다.
 *
 * @param chance            발동 확률(%)
 * @param cooldownSeconds   다시 발동하기까지의 시간
 * @param selfHealthBelow   자신의 체력이 이 % 아래일 때만. 제한이 없으면 100
 * @param targetHealthBelow 대상의 체력이 이 % 아래일 때만. 제한이 없으면 100
 */
public record EffectDef(String id, String name, List<String> description, String trigger, double chance,
                        double cooldownSeconds, double selfHealthBelow, double targetHealthBelow, List<Action> actions) {

    public static final List<String> TRIGGERS =
            List.of("hit", "skill-hit", "crit", "hurt", "kill", "skill-cast", "dodge");

    public sealed interface Action {
    }

    /**
     * @param power        공격력의 %
     * @param kind         null이면 공격력과 마법 공격력 중 높은 쪽
     * @param radius       0이면 대상만. 0보다 크면 중심에서 이 거리 안의 적 모두
     * @param aroundTarget 중심이 대상인지. 대상을 중심으로 하면 대상은 빼고 주변에만 준다
     */
    public record Damage(double power, DamageKind kind, double radius, boolean aroundTarget) implements Action {
    }

    /** RpgStat의 버프나 디버프. 시간이 0이면 효과의 기본 시간. */
    public record Buff(String buff, int tier, double seconds, boolean onTarget) implements Action {
    }

    /** 최대 체력의 %만큼 자신을 회복한다. */
    public record Heal(double percent) implements Action {
    }

    /** 다른 모듈이 읽는 표시를 남긴다. */
    public record Mark(String mark, double seconds) implements Action {
    }

    public record PlaySound(String sound, float volume, float pitch) implements Action {
    }

    public record ShowParticle(Particle particle, int count) implements Action {
    }
}
