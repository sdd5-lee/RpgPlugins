package org.rpg.rpgSkill.hotbar;

/** 스킬 칸마다 정해진 조작. 순서가 칸의 순서와 같다. */
public enum SkillKey {
    RIGHT("우클릭"),
    SNEAK_RIGHT("쉬프트+우클릭"),
    SNEAK_LEFT("쉬프트+좌클릭"),
    DROP("Q"),
    SWAP("F"),
    SNEAK_SWAP("쉬프트+F");

    private final String displayName;

    SkillKey(String displayName) {
        this.displayName = displayName;
    }

    /** 유저에게 보이는 이름. 키를 바꾼 유저에게는 기본 키의 이름으로 보인다. */
    public String displayName() {
        return displayName;
    }

    public static SkillKey of(int slot) {
        return values()[slot];
    }
}
