package org.rpg.rpgStat.buff;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgStat.api.Stat;
import org.rpg.rpgStat.api.StatModifier;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/** 설정 파일의 효과 목록. 잘못 적힌 효과만 건너뛰고 로그에 이유를 남긴다. */
public final class BuffRegistry {

    private final Map<String, BuffDefinition> definitions = new LinkedHashMap<>();

    public BuffRegistry(ConfigurationSection section, Logger logger) {
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(id);
            if (entry == null) {
                logger.warning("효과 '" + id + "'의 형식이 잘못되어 건너뜁니다.");
                continue;
            }
            try {
                definitions.put(id, parse(id, entry));
            } catch (IllegalArgumentException e) {
                logger.warning("효과 '" + id + "'을(를) 건너뜁니다: " + e.getMessage());
            }
        }
    }

    /** id나 표시 이름으로 찾는다. 없으면 null. */
    public BuffDefinition find(String text) {
        BuffDefinition byId = definitions.get(text);
        if (byId != null) return byId;
        for (BuffDefinition definition : definitions.values()) {
            if (definition.name().equals(text)) return definition;
        }
        return null;
    }

    public Collection<BuffDefinition> all() {
        return definitions.values();
    }

    private static BuffDefinition parse(String id, ConfigurationSection section) {
        List<BuffDefinition.StatEntry> stats = new ArrayList<>();
        for (Map<?, ?> raw : section.getMapList("stats")) {
            Stat stat = Stat.find(String.valueOf(raw.get("stat")));
            if (stat == null) throw new IllegalArgumentException("없는 스탯 " + raw.get("stat"));
            StatModifier.Type type = "percent".equals(raw.get("type")) ? StatModifier.Type.PERCENT : StatModifier.Type.FLAT;
            stats.add(new BuffDefinition.StatEntry(stat, type, tiers(raw.get("amount"), "stats.amount")));
        }

        BuffDefinition.Periodic periodic = null;
        if (section.isConfigurationSection("periodic")) {
            double interval = section.getDouble("periodic.interval", 1);
            if (interval <= 0) throw new IllegalArgumentException("periodic.interval은 0보다 커야 합니다");
            periodic = new BuffDefinition.Periodic(Math.max(1, (int) Math.round(interval * 20)),
                    optional(section, "periodic.damage"), optional(section, "periodic.heal"),
                    section.getDouble("periodic.moving", 1));
        }

        Set<BuffDefinition.Restriction> restrictions = EnumSet.noneOf(BuffDefinition.Restriction.class);
        for (String name : section.getStringList("restrict")) {
            restrictions.add(BuffDefinition.Restriction.valueOf(name.toUpperCase(Locale.ROOT)));
        }

        double[] duration = tiers(section.get("duration"), "duration");
        for (double seconds : duration) {
            if (seconds <= 0) throw new IllegalArgumentException("duration은 0보다 커야 합니다");
        }
        return new BuffDefinition(id, section.getString("name", id), section.getBoolean("harmful"),
                new HashSet<>(section.getStringList("tags")), duration, stats, periodic,
                optional(section, "damage-dealt"), optional(section, "damage-taken"), optional(section, "reflect"),
                optional(section, "healing-received"), optional(section, "shield"), restrictions);
    }

    private static double[] optional(ConfigurationSection section, String path) {
        return section.isSet(path) ? tiers(section.get(path), path) : new double[BuffDefinition.MAX_TIER];
    }

    private static double[] tiers(Object value, String path) {
        if (!(value instanceof List<?> list) || list.size() != BuffDefinition.MAX_TIER) {
            throw new IllegalArgumentException(path + "에는 숫자 3개가 필요합니다");
        }
        double[] result = new double[BuffDefinition.MAX_TIER];
        for (int i = 0; i < result.length; i++) {
            if (!(list.get(i) instanceof Number number)) throw new IllegalArgumentException(path + "에 숫자가 아닌 값이 있습니다");
            result[i] = number.doubleValue();
        }
        return result;
    }
}
