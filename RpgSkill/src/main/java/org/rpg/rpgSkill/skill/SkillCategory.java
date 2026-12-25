package org.rpg.rpgSkill.skill;

/** 스킬을 얻는 방법에 따른 분류. */
public enum SkillCategory {
    CLASS("class", "직업"),
    COMMON("common", "공용"),
    HIDDEN("hidden", "히든");

    private final String id;
    private final String displayName;

    SkillCategory(String id, String displayName) {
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
    static SkillCategory find(String text) {
        for (SkillCategory category : values()) {
            if (category.id.equalsIgnoreCase(text)) return category;
        }
        return null;
    }
}
