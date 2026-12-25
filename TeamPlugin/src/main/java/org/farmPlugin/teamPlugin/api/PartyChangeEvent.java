package org.farmPlugin.teamPlugin.api;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import java.util.UUID;

/** 파티가 바뀐 뒤에 알린다. 취소할 수 없다. */
public final class PartyChangeEvent extends Event {

    public enum Reason {
        CREATED,
        JOINED,
        LEFT,
        KICKED,
        /** 접속이 끊긴 채 자리 시간이 지났다. */
        EXPIRED,
        LEADER_CHANGED,
        /** 파티가 사라졌다. 파티장이나 관리자가 해체했으면 마지막 파티원이 파티 정보에 남아 있다. */
        DISBANDED
    }

    private static final HandlerList HANDLERS = new HandlerList();

    private final PartyView party;
    private final Reason reason;
    private final UUID player;

    public PartyChangeEvent(PartyView party, Reason reason, UUID player) {
        this.party = party;
        this.reason = reason;
        this.player = player;
    }

    /** 바뀐 뒤의 파티. */
    public PartyView getParty() {
        return party;
    }

    public Reason getReason() {
        return reason;
    }

    /** 들어오거나 나간 사람, 새 파티장. DISBANDED면 마지막 파티장. */
    public UUID getPlayer() {
        return player;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
