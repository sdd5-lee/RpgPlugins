package org.farmPlugin.teamPlugin.party;

/** 규칙에 맞지 않아 거절했다. 메시지는 유저에게 그대로 보여 준다. */
public final class PartyException extends Exception {

    public PartyException(String message) {
        super(message, null, false, false);
    }
}
