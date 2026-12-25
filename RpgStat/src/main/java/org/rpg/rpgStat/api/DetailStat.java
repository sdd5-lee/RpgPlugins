package org.rpg.rpgStat.api;

/** 전투 계산에 쓰는 스탯. {@code percentUnit}이면 값 자체가 %라서 더하기만 한다. */
public enum DetailStat implements Stat {
    ATTACK("attack", "공격력", false),
    MAGIC_ATTACK("magic-attack", "마법 공격력", false),
    CRIT_DAMAGE("crit-damage", "치명타 피해", true),
    ATTACK_SPEED("attack-speed", "공격 속도", true),
    ARMOR_PENETRATION("armor-penetration", "방어 관통", true),
    MOVE_SPEED("move-speed", "이동 속도", true),
    MAX_HEALTH("max-health", "최대 체력", false),
    HEALTH_REGEN("health-regen", "체력 재생", false),
    CRIT_CHANCE("crit-chance", "치명타 확률", true),
    COOLDOWN_REDUCTION("cooldown-reduction", "재사용 대기시간 감소", true),
    DEFENSE("defense", "방어력", false),
    MAGIC_DEFENSE("magic-defense", "마법 방어력", false),
    STATUS_RESIST("status-resist", "상태 저항", true),
    LIFESTEAL("lifesteal", "흡혈", true);

    private final String id;
    private final String displayName;
    private final boolean percentUnit;

    DetailStat(String id, String displayName, boolean percentUnit) {
        this.id = id;
        this.displayName = displayName;
        this.percentUnit = percentUnit;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String displayName() {
        return displayName;
    }

    public boolean percentUnit() {
        return percentUnit;
    }

    public static DetailStat find(String text) {
        for (DetailStat stat : values()) {
            if (stat.id.equalsIgnoreCase(text) || stat.displayName.equals(text)) return stat;
        }
        return null;
    }
}
