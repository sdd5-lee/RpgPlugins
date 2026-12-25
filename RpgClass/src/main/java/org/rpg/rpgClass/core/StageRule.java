package org.rpg.rpgClass.core;

import java.util.List;
import java.util.Map;

/**
 * config.yml의 전직 단계 하나.
 *
 * @param ascend     전직하면서 초월 레벨로 올린다
 * @param auto       조건을 채우는 즉시 전직한다
 * @param broadcast  서버 전체에 알릴 문구. 없으면 null
 * @param conditions RpgCore의 조건. 다른 모듈이 켜진 뒤에 읽는다
 */
public record StageRule(int stage, int level, boolean ascend, boolean auto, String broadcast, List<Map<?, ?>> conditions) {
}
