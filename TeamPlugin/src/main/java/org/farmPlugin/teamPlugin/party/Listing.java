package org.farmPlugin.teamPlugin.party;

import org.farmPlugin.teamPlugin.api.FinderTarget;

import java.util.List;

/** 파티 찾기 목록의 한 줄. note가 없으면 빈 글자다. */
public record Listing(FinderTarget target, int wanted, String note, String leaderName, List<String> memberNames) {
}
