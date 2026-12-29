package org.rpg.rpgStat.api;

/**
 * 스킬이나 지속 피해가 요청하는 피해.
 *
 * @param kind           피해 종류. null이면 공격력과 마법 공격력 중 높은 쪽을 쓴다
 * @param coefficient    공격력에 곱하는 값. 1.0이 100%
 * @param fixedAttack    공격력 대신 쓸 값. 음수면 공격자의 현재 공격력을 쓴다
 * @param canCrit        치명타가 나올 수 있는지
 * @param triggerEffects 흡혈과 반사를 발동하는지. 다른 플러그인도 이 값이 false면 추가 효과를 발동하지 않는다
 * @param ignoreDefense  방어력을 무시하는지
 * @param basic          기본 공격으로 볼지. 무기 인챈트와 기본 공격에 붙는 효과가 발동한다
 */
public record DamageRequest(DamageKind kind, double coefficient, double fixedAttack, boolean canCrit,
                            boolean triggerEffects, boolean ignoreDefense, boolean basic) {

    public DamageRequest(DamageKind kind, double coefficient, double fixedAttack, boolean canCrit, boolean triggerEffects, boolean ignoreDefense) {
        this(kind, coefficient, fixedAttack, canCrit, triggerEffects, ignoreDefense, false);
    }

    /** 실제로 쓸 피해 종류. 정하지 않았으면 높은 쪽. */
    public DamageKind kindFor(StatSnapshot stats) {
        return kind != null ? kind : DamageKind.higher(stats);
    }

    /** 스킬 한 번. 치명타와 흡혈이 발동하고, 무기 인챈트는 발동하지 않는다. */
    public static DamageRequest skill(DamageKind kind, double coefficient) {
        return new DamageRequest(kind, coefficient, -1, true, true, false);
    }

    /** 플러그인이 대신 쏘는 기본 공격. 지팡이의 마법 구슬처럼 바닐라 투사체가 아닌 것에 쓴다. */
    public static DamageRequest basic(DamageKind kind, double coefficient) {
        return new DamageRequest(kind, coefficient, -1, true, true, false, true);
    }

    /** 어떤 직업이 써도 손해가 없도록 공격력과 마법 공격력 중 높은 쪽으로 계산하는 스킬. */
    public static DamageRequest skillByHigherAttack(double coefficient) {
        return new DamageRequest(null, coefficient, -1, true, true, false);
    }

    /** 정해진 공격력으로 주는 광역 추가 피해. 다른 효과를 다시 발동하지 않는다. */
    public static DamageRequest splash(DamageKind kind, double attack, double coefficient) {
        return new DamageRequest(kind, coefficient, Math.max(0, attack), false, false, false);
    }

    /** 지속 피해. 효과를 건 순간의 공격력을 쓴다. */
    public static DamageRequest overTime(DamageKind kind, double attack) {
        return new DamageRequest(kind, 1, Math.max(0, attack), false, false, false);
    }

    /** 방어력과 상관없이 정해진 만큼 주는 피해. */
    public static DamageRequest fixed(double amount) {
        return new DamageRequest(DamageKind.PHYSICAL, 1, Math.max(0, amount), false, false, true);
    }
}
