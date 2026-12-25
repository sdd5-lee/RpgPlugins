package org.rpg.rpgStat.api;

/** 유저가 포인트로 찍는 스탯. 찍으면 연결된 세부 스탯이 오른다. */
public enum GeneralStat implements Stat {
    STRENGTH("strength", "힘"),
    DEXTERITY("dexterity", "민첩"),
    VITALITY("vitality", "체력"),
    WISDOM("wisdom", "지혜"),
    ENDURANCE("endurance", "인내");

    private final String id;
    private final String displayName;

    GeneralStat(String id, String displayName) {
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

    public static GeneralStat find(String text) {
        for (GeneralStat stat : values()) {
            if (stat.id.equalsIgnoreCase(text) || stat.displayName.equals(text)) return stat;
        }
        return null;
    }
}
