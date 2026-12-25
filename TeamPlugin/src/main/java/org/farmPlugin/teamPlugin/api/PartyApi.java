package org.farmPlugin.teamPlugin.api;

import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** ServicesManager로 얻는다. 모든 기능은 메인 스레드에서 부른다. */
public interface PartyApi {

    Optional<PartyView> getParty(UUID player);

    Optional<PartyView> getPartyById(UUID partyId);

    /** 같은 파티인지. 자기 자신은 파티가 없어도 참이다. */
    boolean areTogether(UUID first, UUID second);

    /** 접속 중인 파티원을 들어온 순서대로 준다. 파티가 없으면 자기 자신만 들어 있다. */
    List<Player> getOnlineMembers(Player player);

    /** 새 인원, 추방, 해체를 막는다. 스스로 나가기와 자리 만료는 막지 않는다. 서버를 다시 켜면 풀린다. */
    void lock(UUID partyId, String reason);

    void unlock(UUID partyId);

    /** 점수판에 보여 줄 상태. 파티가 없으면 아무 일도 하지 않는다. */
    void setMemberState(UUID player, MemberState state);

    /** 모집 목적을 추가한다. 같은 id가 있으면 바꾼다. */
    void addFinderTarget(FinderTarget target);
}
