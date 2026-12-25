package org.rpg.rpgStat.api;

/** 전투와 분리된 드롭 스탯. 포인트로 찍을 수 없고 장비, 버프, 도감 보상으로만 오른다. */
public enum DropStat implements Stat {
    LUCK("luck", "행운");

    private final String id;
    private final String displayName;

    DropStat(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String displayName() {
        return displayName;
    }

    public static DropStat find(String text) {
        for (DropStat stat : values()) {
            if (stat.id.equalsIgnoreCase(text) || stat.displayName.equals(text)) return stat;
        }
        return null;
    }
}
