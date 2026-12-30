package org.rpg.rpgItem.content;

/** 룬을 넣는 곳의 분류. 같은 룬도 넣는 곳에 따라 다른 인챈트가 된다. */
public enum RuneTarget {
    MELEE("근접 무기, 지팡이"),
    RANGED("활"),
    ARMOR("방어구, 방패");

    private final String displayName;

    RuneTarget(String displayName) {
        this.displayName = displayName;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public String displayName() {
        return displayName;
    }

    public static RuneTarget of(ItemDef.Equipment equipment) {
        if (equipment.traitSlot() != EquipSlot.MAINHAND) return ARMOR;
        return equipment.weaponType().ranged() ? RANGED : MELEE;
    }
}
