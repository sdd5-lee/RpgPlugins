package org.farmPlugin.teamPlugin.api;

/** 점수판에 보여 줄 상태. 쓰러짐을 처리하는 일은 RpgDungeon이 맡고 파티는 표시만 한다. */
public enum MemberState {
    NORMAL,
    DOWNED,
    SPECTATING
}
