package org.rpg.rpgStat.buff;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgStat.api.DamageKind;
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
import java.util.function.Consumer;

/** 설정 파일의 효과 목록. 잘못 적힌 효과만 건너뛴다. */
public final class BuffRegistry {

    private final Map<String, BuffDefinition> definitions = new LinkedHashMap<>();

    /** @param problems 건너뛴 이유를 받는다 */
    public BuffRegistry(ConfigurationSection section, Consumer<String> problems) {
        if (section == null) return;
        for (String id : section.getKeys(false)) {
            ConfigurationSection entry = section.getConfigurationSection(id);
            if (entry == null) {
                problems.accept("효과 '" + id + "'의 형식이 잘못되어 건너뜁니다.");
                continue;
            }
            try {
                definitions.put(id, parse(id, entry));
            } catch (IllegalArgumentException e) {
                problems.accept("효과 '" + id + "'을(를) 건너뜁니다: " + e.getMessage());
            }
        }
    }

    /** id나 표시 이름으로 찾는다. 명령어에서 쓸 수 있게 이름의 띄어쓰기는 무시한다. 없으면 null. */
    public BuffDefinition find(String text) {
        BuffDefinition byId = definitions.get(text);
        if (byId != null) return byId;
        for (BuffDefinition definition : definitions.values()) {
            if (definition.commandName().equals(text.replace(" ", ""))) return definition;
        }
        return null;
    }

    /** id가 정확히 같은 것. 없으면 null. */
    public BuffDefinition get(String id) {
        return definitions.get(id);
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
            if (interval <= 0) throw new IllegalArgumentException("주기 효과의 간격(periodic.interval)은 0보다 커야 합니다");
            DamageKind kind = DamageKind.find(section.getString("periodic.kind", "physical"));
            if (kind == null) throw new IllegalArgumentException("periodic.kind는 physical이나 magic이어야 합니다");
            periodic = new BuffDefinition.Periodic(Math.max(1, (int) Math.round(interval * 20)), kind,
                    optional(section, "periodic.damage"), optional(section, "periodic.heal"),
                    section.getDouble("periodic.moving", 1));
        }

        Set<BuffDefinition.Restriction> restrictions = EnumSet.noneOf(BuffDefinition.Restriction.class);
        for (String name : section.getStringList("restrict")) {
            try {
                restrictions.add(BuffDefinition.Restriction.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("restrict에 쓸 수 없는 값 " + name, e);
            }
        }

        boolean persistent = section.getBoolean("persistent");
        // 풀어 줄 때까지 유지하는 효과는 시간이 줄지 않으므로 0보다 크기만 하면 된다
        double[] duration = tiers(persistent ? Integer.valueOf(1) : section.get("duration"), "지속 시간(duration)");
        for (double seconds : duration) {
            if (seconds <= 0) throw new IllegalArgumentException("지속 시간(duration)은 0보다 커야 합니다");
        }
        BuffDefinition.BossRules bossRules = new BuffDefinition.BossRules(persistent, section.getString("description", ""),
                optional(section, "consumable-healing"),
                section.isSet("potion-limit") ? tiers(section.get("potion-limit"), "potion-limit") : null,
                section.getBoolean("darkness"), optional(section, "outside-damage"),
                new HashSet<>(section.getStringList("blocked-skills")));
        return new BuffDefinition(id, section.getString("name", id), section.getBoolean("harmful"),
                new HashSet<>(section.getStringList("tags")), duration, stats, periodic,
                optional(section, "damage-dealt"), optional(section, "damage-taken"), optional(section, "reflect"),
                optional(section, "healing-received"), optional(section, "shield"), restrictions,
                section.getBoolean("players-only"), bossRules);
    }

    private static double[] optional(ConfigurationSection section, String path) {
        return section.isSet(path) ? tiers(section.get(path), path) : new double[BuffDefinition.MAX_TIER];
    }

    /** 숫자 하나만 적으면 세 단계에 모두 쓴다. */
    private static double[] tiers(Object value, String path) {
        if (value instanceof Number same) return new double[]{same.doubleValue(), same.doubleValue(), same.doubleValue()};
        if (!(value instanceof List<?> list) || list.size() != BuffDefinition.MAX_TIER) {
            throw new IllegalArgumentException(path + "에는 숫자 하나나 3개가 필요합니다");
        }
        double[] result = new double[BuffDefinition.MAX_TIER];
        for (int i = 0; i < result.length; i++) {
            if (!(list.get(i) instanceof Number number)) throw new IllegalArgumentException(path + "에 숫자가 아닌 값이 있습니다");
            result[i] = number.doubleValue();
        }
        return result;
    }
}
