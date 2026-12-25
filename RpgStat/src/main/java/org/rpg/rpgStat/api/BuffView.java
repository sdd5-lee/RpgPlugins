package org.rpg.rpgStat.api;

import java.util.UUID;

/**
 * 걸려 있는 효과의 정보.
 *
 * @param source      건 대상. 없으면 null
 * @param persistent  풀어 줄 때까지 유지되는 보스전 디버프. 남은 시간은 의미가 없다
 * @param potionsUsed 물약 제한이 있을 때 쓴 물약 수
 * @param potionLimit 쓸 수 있는 물약 수. 제한이 없으면 -1
 */
public record BuffView(String id, String displayName, boolean harmful, int tier, int remainingTicks, UUID source,
                       boolean persistent, int potionsUsed, int potionLimit) {
}
