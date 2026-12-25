package org.farmPlugin.teamPlugin.party;

import org.farmPlugin.teamPlugin.api.PartyChangeEvent;
import org.farmPlugin.teamPlugin.api.PartyView;

import java.util.UUID;

/** PartyService가 파티를 바꾼 뒤에 부른다. */
public interface PartyListener {

    void changed(PartyView party, PartyChangeEvent.Reason reason, UUID player, String playerName);

    /** 원하는 인원이 차서 모집을 내렸다. */
    void listingFilled(PartyView party);
}
