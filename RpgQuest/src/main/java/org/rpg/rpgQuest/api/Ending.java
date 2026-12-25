package org.rpg.rpgQuest.api;

/** 라그나로크의 두 결말. */
public enum Ending {
    /** 불씨가 모자란 채로 쓰러뜨렸다. 시간이 되돌아간다. */
    REBIRTH("rebirth"),
    /** 불씨를 모두 끄고 쓰러뜨렸다. */
    HERO("hero");

    private final String id;

    Ending(String id) {
        this.id = id;
    }

    /** 설정과 저장 파일에 쓰는 이름. */
    public String id() {
        return id;
    }

    /** 없는 이름이면 null. */
    public static Ending find(String id) {
        for (Ending ending : values()) if (ending.id.equals(id)) return ending;
        return null;
    }
}
