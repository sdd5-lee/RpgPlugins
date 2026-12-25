package org.rpg.rpgItem.content;

import org.rpg.rpgStat.api.DamageKind;

/**
 * 무기 종류.
 *
 * @param attackSpeed 1초에 휘두르는 횟수. 0이면 바탕 아이템의 값을 그대로 쓴다
 * @param ranged      쏘는 무기인지. 들고 직접 때리면 피해가 줄어든다
 */
public record WeaponType(String id, String name, DamageKind kind, double attackSpeed, boolean ranged) {
}
