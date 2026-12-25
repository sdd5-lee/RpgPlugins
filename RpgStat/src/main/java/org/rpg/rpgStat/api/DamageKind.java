package org.rpg.rpgStat.api;

/** 피해 종류. 한 공격은 둘 중 하나이고 섞이지 않는다. */
public enum DamageKind {
    PHYSICAL("physical", DetailStat.ATTACK, DetailStat.DEFENSE),
    MAGIC("magic", DetailStat.MAGIC_ATTACK, DetailStat.MAGIC_DEFENSE);

    private final String id;
    private final DetailStat attack;
    private final DetailStat defense;

    DamageKind(String id, DetailStat attack, DetailStat defense) {
        this.id = id;
        this.attack = attack;
        this.defense = defense;
    }

    public String id() {
        return id;
    }

    /** 이 피해의 기준이 되는 공격 스탯. */
    public DetailStat attack() {
        return attack;
    }

    /** 이 피해를 줄이는 방어 스탯. */
    public DetailStat defense() {
        return defense;
    }

    /** 공격력과 마법 공격력 중 높은 쪽의 종류. 같으면 물리. */
    public static DamageKind higher(StatSnapshot stats) {
        return stats.get(DetailStat.MAGIC_ATTACK) > stats.get(DetailStat.ATTACK) ? MAGIC : PHYSICAL;
    }

    /** 없으면 null. */
    public static DamageKind find(String text) {
        for (DamageKind kind : values()) {
            if (kind.id.equalsIgnoreCase(text)) return kind;
        }
        return null;
    }
}
