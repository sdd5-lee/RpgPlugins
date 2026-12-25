package org.farmPlugin.teamPlugin.party;

import java.util.Map;
import java.util.UUID;

/** 파일에 저장하는 값. members는 들어온 순서대로 UUID와 마지막 이름이다. */
public record SavedParty(UUID id, UUID leader, Map<UUID, String> members) {
}
