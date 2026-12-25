package org.rpg.rpgItem.api;

/** 등급. 낮은 것부터 차례로 있다. */
public enum Grade {
    COMMON, UNCOMMON, RARE, EPIC, LEGENDARY, MYTHIC;

    /** 고유 효과를 가질 수 있는 등급인지. */
    public boolean hasUniqueEffect() {
        return this == LEGENDARY || this == MYTHIC;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** 없으면 null. */
    public static Grade find(String text) {
        for (Grade grade : values()) {
            if (grade.name().equalsIgnoreCase(text)) return grade;
        }
        return null;
    }
}
