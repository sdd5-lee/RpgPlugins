package org.rpg.rpgItem.content;

/** 능력이 발동하는 상황. */
public enum Trigger {
    HIT("hit", "기본 공격이 맞으면"),
    SKILL_HIT("skill-hit", "스킬이 맞으면"),
    CRIT("crit", "치명타가 나면"),
    HURT("hurt", "맞으면"),
    KILL("kill", "적을 처치하면"),
    SKILL_CAST("skill-cast", "스킬을 쓰면"),
    DODGE("dodge", "회피하면"),
    RIGHT_CLICK("right-click", "우클릭하면"),
    LEFT_CLICK("left-click", "좌클릭하면"),
    SNEAK_RIGHT_CLICK("sneak-right-click", "쉬프트+우클릭하면"),
    SNEAK_LEFT_CLICK("sneak-left-click", "쉬프트+좌클릭하면"),
    DROP("drop", "버리기 키(Q)를 누르면");

    private final String id;
    private final String phrase;

    Trigger(String id, String phrase) {
        this.id = id;
        this.phrase = phrase;
    }

    public String id() {
        return id;
    }

    /** 예: "치명타가 나면" */
    public String phrase() {
        return phrase;
    }

    /** 이 부위의 장비로 발동할 수 있는지. 왼손에 든 장비는 좌클릭과 버리기 키를 받지 못한다. */
    public boolean worksIn(EquipSlot slot) {
        return switch (this) {
            case RIGHT_CLICK, SNEAK_RIGHT_CLICK -> slot == EquipSlot.MAINHAND || slot == EquipSlot.OFFHAND;
            case LEFT_CLICK, SNEAK_LEFT_CLICK, DROP -> slot == EquipSlot.MAINHAND;
            default -> true;
        };
    }

    /** 없으면 null. */
    public static Trigger find(String id) {
        for (Trigger trigger : values()) {
            if (trigger.id.equals(id)) return trigger;
        }
        return null;
    }
}
