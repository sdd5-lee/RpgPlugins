package org.rpg.rpgMob.api;

/**
 * 몬스터를 부를 때의 옵션.
 *
 * @param healthMultiplier 최대 체력에 곱하는 값. 보스의 인원별 체력에 쓴다
 * @param rewards          false면 주인을 정하지 않고 경험치, 돈, 전리품을 주지 않는다. 처치 이벤트도 부르지 않는다
 */
public record SpawnOptions(double healthMultiplier, boolean rewards) {

    public static final SpawnOptions DEFAULT = new SpawnOptions(1, true);

    public SpawnOptions {
        if (!(healthMultiplier > 0) || Double.isInfinite(healthMultiplier)) {
            throw new IllegalArgumentException("체력 배율은 0보다 커야 합니다: " + healthMultiplier);
        }
    }
}
