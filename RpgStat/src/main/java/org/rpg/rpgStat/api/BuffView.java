package org.rpg.rpgStat.api;

import java.util.UUID;

/** 걸려 있는 효과의 정보. {@code source}는 건 대상이며 없으면 null. */
public record BuffView(String id, String displayName, boolean harmful, int tier, int remainingTicks, UUID source) {
}
