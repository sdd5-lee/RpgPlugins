package org.rpg.rpgMob.content;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DetailStat;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** 설정 값을 읽으면서 검사한다. 잘못된 값이면 IllegalArgumentException. */
public final class Yaml {

    private Yaml() {
    }

    static double number(ConfigurationSection section, String key, double minimum) {
        if (!(section.get(key) instanceof Number number)) throw new IllegalArgumentException(key + "에는 숫자가 필요합니다");
        double value = number.doubleValue();
        if (!(value >= minimum) || Double.isInfinite(value)) throw new IllegalArgumentException(key + "은(는) " + minimum + " 이상이어야 합니다");
        return value;
    }

    /** 적지 않았으면 1. */
    static double multiplier(ConfigurationSection section, String key) {
        return section.contains(key) ? number(section, key, 0) : 1;
    }

    /** 적지 않았으면 {@code fallback}. */
    public static int whole(ConfigurationSection section, String key, int fallback, int minimum) {
        if (!section.contains(key)) return fallback;
        if (!(section.get(key) instanceof Integer value) || value < minimum) throw new IllegalArgumentException(key + "에는 " + minimum + " 이상의 정수가 필요합니다");
        return value;
    }

    static DetailStat stat(String id) {
        DetailStat stat = DetailStat.find(id);
        if (stat == null) throw new IllegalArgumentException("없는 스탯입니다: " + id);
        return stat;
    }

    static Map<DetailStat, Double> stats(ConfigurationSection section) {
        Map<DetailStat, Double> stats = new EnumMap<>(DetailStat.class);
        if (section == null) return stats;
        for (String key : section.getKeys(false)) stats.put(stat(key), number(section, key, 0));
        return stats;
    }

    /** {@code level: [최소, 최대]}. */
    public static int[] levels(ConfigurationSection section) {
        List<?> raw = section.getList("level");
        if (raw == null || raw.size() != 2 || !(raw.get(0) instanceof Integer min) || !(raw.get(1) instanceof Integer max)) {
            throw new IllegalArgumentException("level은 [최소, 최대]로 적습니다");
        }
        if (min < 1 || max < min) throw new IllegalArgumentException("level의 범위가 잘못되었습니다: " + min + "~" + max);
        return new int[]{min, max};
    }

    public static MobDef mob(String id, ConfigurationSection section, Settings settings) {
        String roleId = section.getString("role", "");
        Role role = settings.roles().get(roleId);
        if (role == null) throw new IllegalArgumentException("없는 역할입니다: " + roleId);
        int[] levels = levels(section);
        DamageKind kind = DamageKind.find(section.getString("attack-kind", DamageKind.PHYSICAL.id()));
        if (kind == null) throw new IllegalArgumentException("attack-kind에는 physical이나 magic을 씁니다");
        return new MobDef(id, role, levels[0], levels[1], kind, stats(section.getConfigurationSection("stats")),
                multiplier(section, "exp"), multiplier(section, "money"), new HashSet<>(section.getStringList("immune")),
                Drop.parseAll(section.getList("drops")));
    }
}
