package org.rpg.rpgItem.content;

import org.bukkit.Particle;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgStat.api.DamageKind;

import java.util.List;

/**
 * 장비에 넣는 능력. "언제"와 "무엇을"의 조합이다.
 *
 * @param minGrade          넣을 수 있는 가장 낮은 등급. 전설부터인 것이 고유 효과다
 * @param chance            발동 확률(%)
 * @param cooldownSeconds   다시 발동하기까지의 시간
 * @param selfHealthBelow   자신의 체력이 이 % 아래일 때만. 제한이 없으면 100
 * @param targetHealthBelow 대상의 체력이 이 % 아래일 때만. 제한이 없으면 100
 */
public record EffectDef(String id, String name, Grade minGrade, List<String> description, Trigger trigger, double chance,
                        double cooldownSeconds, double selfHealthBelow, double targetHealthBelow, List<Action> actions) {

    /** 대상이 없으면 할 일이 없거나 명령어의 자리를 채울 수 없는지. */
    public boolean needsTarget() {
        return targetHealthBelow < 100 || actions.stream().anyMatch(action -> switch (action) {
            case Damage damage -> damage.radius() <= 0;
            case Buff buff -> buff.onTarget();
            case Push push -> true;
            case RunCommand command -> command.text().contains(CommandText.TARGET);
            default -> false;
        });
    }

    public boolean hasCommand() {
        return actions.stream().anyMatch(RunCommand.class::isInstance);
    }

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

    /** 대상을 밀어낸다. 0보다 작으면 끌어당긴다. */
    public record Push(double power) implements Action {
    }

    /**
     * 명령어를 실행한다.
     *
     * @param text    앞의 /를 뺀 명령어. {@link CommandText}의 자리 표시를 쓸 수 있다
     * @param console 콘솔 권한으로 실행할지. 아니면 장비를 쓴 유저의 권한으로 실행한다
     */
    public record RunCommand(String text, boolean console) implements Action {
    }

    /** 다른 모듈이 읽는 표시를 남긴다. */
    public record Mark(String mark, double seconds) implements Action {
    }

    /** 번개 모양과 소리. 피해는 없다. */
    public record Lightning() implements Action {
    }

    public record PlaySound(String sound, float volume, float pitch) implements Action {
    }

    public record ShowParticle(Particle particle, int count) implements Action {
    }
}
