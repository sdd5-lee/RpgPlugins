package org.rpg.rpgItem.content;

import org.bukkit.inventory.EquipmentSlot;

/** 장비 부위. */
public enum EquipSlot {
    MAINHAND("무기", EquipmentSlot.HAND),
    OFFHAND("보조 장비", EquipmentSlot.OFF_HAND),
    HELMET("투구", EquipmentSlot.HEAD),
    CHESTPLATE("갑옷", EquipmentSlot.CHEST),
    LEGGINGS("각반", EquipmentSlot.LEGS),
    BOOTS("신발", EquipmentSlot.FEET);

    private final String displayName;
    private final EquipmentSlot bukkit;

    EquipSlot(String displayName, EquipmentSlot bukkit) {
        this.displayName = displayName;
        this.bukkit = bukkit;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public String displayName() {
        return displayName;
    }

    public EquipmentSlot bukkit() {
        return bukkit;
    }

    /** RpgStat에 등록하는 출처 이름. */
    public String source() {
        return "rpgitem:" + id();
    }

    /** 바닐라 부위에 맞는 장비 부위. 갑옷과 보조 손이 아니면 무기. */
    public static EquipSlot of(EquipmentSlot bukkit) {
        for (EquipSlot slot : values()) {
            if (slot.bukkit == bukkit) return slot;
        }
        return MAINHAND;
    }

    /** 없으면 null. */
    public static EquipSlot find(String text) {
        for (EquipSlot slot : values()) {
            if (slot.name().equalsIgnoreCase(text)) return slot;
        }
        return null;
    }
}
