package org.rpg.rpgSkill.skill;

public enum SkillType {
    ATTACK("attack", "공격"),
    BUFF("buff", "버프"),
    PASSIVE("passive", "패시브");

    private final String id;
    private final String displayName;

    SkillType(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    /** 없으면 null. */
    static SkillType find(String text) {
        for (SkillType type : values()) {
            if (type.id.equalsIgnoreCase(text)) return type;
        }
        return null;
    }
}
