package org.farmPlugin.teamPlugin.party;

/** 시간은 모두 밀리초. */
public record PartySettings(int maxSize, long seatMillis, long leaderTransferMillis, long requestMillis, int noteLength) {
}
