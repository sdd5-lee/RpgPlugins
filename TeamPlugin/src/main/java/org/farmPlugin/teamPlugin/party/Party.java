package org.farmPlugin.teamPlugin.party;

import org.farmPlugin.teamPlugin.api.MemberState;
import org.farmPlugin.teamPlugin.api.PartyView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 파티 하나. 규칙은 PartyService가 확인하고, 여기서는 값만 가진다. */
final class Party {

    private static final long ONLINE = -1;

    static final class Member {
        String name;
        MemberState state = MemberState.NORMAL;
        private long offlineSince = ONLINE;

        Member(String name) {
            this.name = name;
        }

        boolean online() {
            return offlineSince == ONLINE;
        }

        void setOnline() {
            offlineSince = ONLINE;
        }

        void setOffline(long now) {
            offlineSince = now;
        }

        boolean offlineFor(long now, long millis) {
            return !online() && now - offlineSince >= millis;
        }
    }

    final UUID id;
    final Map<UUID, Member> members = new LinkedHashMap<>();
    UUID leader;
    String lockReason;

    Party(UUID id, UUID leader) {
        this.id = id;
        this.leader = leader;
    }

    /** 접속 중인 사람 가운데 가장 먼저 들어온 사람. 없으면 null. */
    UUID firstOnline() {
        for (Map.Entry<UUID, Member> entry : members.entrySet()) {
            if (entry.getValue().online()) return entry.getKey();
        }
        return null;
    }

    PartyView view() {
        Set<UUID> online = new LinkedHashSet<>();
        members.forEach((uuid, member) -> {
            if (member.online()) online.add(uuid);
        });
        return new PartyView(id, leader, new ArrayList<>(members.keySet()), online, lockReason);
    }
}
