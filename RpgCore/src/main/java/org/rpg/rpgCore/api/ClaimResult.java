package org.rpg.rpgCore.api;

/** 한 번만 주는 보상을 요청한 결과. */
public enum ClaimResult {
    /** 받아들였다. 받았다는 기록을 저장한 뒤에 보상을 준다. */
    ACCEPTED,
    /** 이미 받은 출처다. */
    ALREADY_CLAIMED
}
