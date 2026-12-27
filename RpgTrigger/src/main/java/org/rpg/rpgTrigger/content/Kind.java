package org.rpg.rpgTrigger.content;

/** 무엇이 트리거를 움직이는지. */
public enum Kind {
    COMMAND("commands", "명령어"),
    CLICK("clicks", "클릭"),
    AREA("areas", "구역");

    /** triggers.yml의 묶음 이름. */
    private final String key;
    private final String label;

    Kind(String key, String label) {
        this.key = key;
        this.label = label;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    /** 없는 이름이면 null. */
    public static Kind find(String label) {
        for (Kind kind : values()) if (kind.label.equals(label)) return kind;
        return null;
    }
}
