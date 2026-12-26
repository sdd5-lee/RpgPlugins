package org.rpg.rpgClass.item;

import java.util.List;

/** 우클릭해서 쓰는 직업 아이템. RpgCore에서는 "rpgclass:change-ticket"처럼 부른다. */
public enum Ticket {

    CHANGE("change-ticket", "직업 변경권", "§d", List.of("§7우클릭하면 다른 직업으로", "§7바꿀 수 있습니다.")),
    WEAPON("weapon-ticket", "직업무기 얻기권", "§b", List.of("§7우클릭하면 지금 직업의", "§7무기를 받습니다."));

    private final String id;
    private final String displayName;
    private final String color;
    private final List<String> lore;

    Ticket(String id, String displayName, String color, List<String> lore) {
        this.id = id;
        this.displayName = displayName;
        this.color = color;
        this.lore = lore;
    }

    public String id() {
        return id;
    }

    /** RpgCore에서 쓰는 아이템 이름. */
    public String itemId() {
        return Tickets.NAMESPACE + ":" + id;
    }

    public String displayName() {
        return displayName;
    }

    String title() {
        return color + displayName;
    }

    List<String> lore() {
        return lore;
    }

    /** 없는 이름이면 null. */
    static Ticket find(String id) {
        for (Ticket ticket : values()) {
            if (ticket.id.equals(id)) return ticket;
        }
        return null;
    }
}
