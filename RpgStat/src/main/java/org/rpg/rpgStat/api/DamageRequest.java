package org.rpg.rpgStat.api;

/**
 * 스킬이나 지속 피해가 요청하는 피해.
 *
 * @param coefficient    공격력에 곱하는 값. 1.0이 100%
 * @param fixedAttack    공격력 대신 쓸 값. 음수면 공격자의 현재 공격력을 쓴다
 * @param canCrit        치명타가 나올 수 있는지
 * @param triggerEffects 흡혈과 반사를 발동하는지. 다른 플러그인도 이 값이 false면 추가 효과를 발동하지 않는다
 * @param ignoreDefense  방어력을 무시하는지
 */
public record DamageRequest(double coefficient, double fixedAttack, boolean canCrit,
                            boolean triggerEffects, boolean ignoreDefense) {

    /** 스킬 한 번. 치명타와 흡혈이 발동한다. */
    public static DamageRequest skill(double coefficient) {
        return new DamageRequest(coefficient, -1, true, true, false);
    }

    /** 광역 추가 피해처럼 다른 효과를 다시 발동하면 안 되는 피해. */
    public static DamageRequest secondary(double coefficient) {
        return new DamageRequest(coefficient, -1, false, false, false);
    }

    /** 지속 피해. 효과를 건 순간의 공격력을 쓴다. */
    public static DamageRequest overTime(double attack) {
        return new DamageRequest(1, Math.max(0, attack), false, false, false);
    }

    /** 방어력과 상관없이 정해진 만큼 주는 피해. */
    public static DamageRequest fixed(double amount) {
        return new DamageRequest(1, Math.max(0, amount), false, false, true);
    }
}
