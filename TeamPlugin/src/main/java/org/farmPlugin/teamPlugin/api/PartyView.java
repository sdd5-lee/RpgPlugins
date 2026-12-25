package org.farmPlugin.teamPlugin.api;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 부른 순간의 파티를 복사한 읽기 전용 값. 파티가 바뀌어도 이 값은 바뀌지 않는다.
 *
 * @param members    들어온 순서의 파티원. 접속이 끊겨 자리만 남은 사람도 들어 있다
 * @param online     접속 중인 파티원
 * @param lockReason 잠긴 이유. 잠기지 않았으면 null
 */
public record PartyView(UUID id, UUID leader, List<UUID> members, Set<UUID> online, String lockReason) {

    public PartyView {
        members = List.copyOf(members);
        online = Set.copyOf(online);
    }

    public int size() {
        return members.size();
    }

    public boolean isLeader(UUID player) {
        return leader.equals(player);
    }

    public boolean isLocked() {
        return lockReason != null;
    }
}
