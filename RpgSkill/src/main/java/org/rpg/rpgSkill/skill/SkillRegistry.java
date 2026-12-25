package org.rpg.rpgSkill.skill;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.Stat;
import org.rpg.rpgStat.api.StatModifier;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** skills 폴더의 모든 yml을 읽는다. 잘못된 스킬은 그 스킬만 빼고 이유를 로그에 남긴다. */
public final class SkillRegistry {

    private static final Pattern ID = Pattern.compile("[a-z0-9_-]+");
    /** 스킬 레벨에 따른 RpgStat 효과의 단계. 스킬이 따로 정하지 않으면 이 값을 쓴다. */
    public static final String TIER = "tier";

    private final Map<String, SkillDefinition> skills;

    private SkillRegistry(Map<String, SkillDefinition> skills) {
        this.skills = Collections.unmodifiableMap(skills);
    }

    public Collection<SkillDefinition> all() {
        return skills.values();
    }

    /** 없으면 null. */
    public SkillDefinition get(String id) {
        return id == null ? null : skills.get(id);
    }

    /** id나 띄어쓰기를 뺀 이름으로 찾는다. 없으면 null. */
    public SkillDefinition find(String text) {
        SkillDefinition byId = skills.get(text.toLowerCase(Locale.ROOT));
        if (byId != null) return byId;
        for (SkillDefinition skill : skills.values()) {
            if (commandName(skill).equals(text)) return skill;
        }
        return null;
    }

    public static String commandName(SkillDefinition skill) {
        return skill.name().replace(" ", "");
    }

    public static SkillRegistry load(Path folder, int defaultMaxLevel, LevelValue defaultTier, Logger logger) throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(folder)) {
            files = walk.filter(path -> path.getFileName().toString().endsWith(".yml")).sorted().toList();
        }
        Map<String, SkillDefinition> skills = new LinkedHashMap<>();
        for (Path file : files) {
            YamlConfiguration yaml = new YamlConfiguration();
            try {
                yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
            } catch (InvalidConfigurationException e) {
                logger.warning("스킬 파일을 읽지 못해 건너뜁니다: " + folder.relativize(file) + " - " + e.getMessage());
                continue;
            }
            for (String id : yaml.getKeys(false)) {
                try {
                    ConfigurationSection section = yaml.getConfigurationSection(id);
                    if (section == null) throw new IllegalArgumentException("내용이 없습니다");
                    if (skills.containsKey(id)) throw new IllegalArgumentException("같은 id가 이미 있습니다");
                    skills.put(id, parse(id, section, defaultMaxLevel, defaultTier));
                } catch (IllegalArgumentException e) {
                    logger.warning("스킬을 건너뜁니다: " + folder.relativize(file) + "의 " + id + " - " + e.getMessage());
                }
            }
        }
        return new SkillRegistry(skills);
    }

    private static SkillDefinition parse(String id, ConfigurationSection section, int defaultMaxLevel, LevelValue defaultTier) {
        if (!ID.matcher(id).matches()) throw new IllegalArgumentException("id에는 소문자, 숫자, -, _만 쓸 수 있습니다");
        SkillCategory category = require(SkillCategory.find(section.getString("category")), "category는 class, common, hidden 중 하나여야 합니다");
        SkillType type = require(SkillType.find(section.getString("type")), "type은 attack, buff, passive 중 하나여야 합니다");
        String iconName = section.getString("icon", "BOOK");
        Material icon = Material.matchMaterial(iconName);
        if (icon == null || !icon.isItem() || icon.isAir()) throw new IllegalArgumentException("없는 아이템입니다: " + iconName);
        int maxLevel = section.getInt("max-level", defaultMaxLevel);
        if (maxLevel < 1) throw new IllegalArgumentException("max-level은 1 이상이어야 합니다");

        String kindName = section.getString("kind", "higher");
        DamageKind kind = DamageKind.find(kindName);
        if (kind == null && !kindName.equals("higher")) throw new IllegalArgumentException("kind는 physical, magic, higher 중 하나여야 합니다");

        Map<String, LevelValue> values = new LinkedHashMap<>();
        values.put(TIER, defaultTier);
        ConfigurationSection rawValues = section.getConfigurationSection("values");
        if (rawValues != null) {
            for (String key : rawValues.getKeys(false)) values.put(key, LevelValue.parse(rawValues, key, maxLevel));
        }

        String mythic = section.getString("mythic");
        List<PassiveEffect> effects = new ArrayList<>();
        for (Map<?, ?> raw : section.getMapList("effects")) effects.add(parseEffect(raw, values.keySet(), mythic));

        LevelValue cooldown = LevelValue.fixed(0);
        if (type == SkillType.PASSIVE) {
            if (effects.isEmpty()) throw new IllegalArgumentException("패시브에는 effects가 필요합니다");
        } else {
            if (mythic == null) throw new IllegalArgumentException("mythic에 MythicMobs 스킬 이름을 적어야 합니다");
            if (!effects.isEmpty()) throw new IllegalArgumentException("effects는 패시브에만 쓸 수 있습니다");
            cooldown = LevelValue.parse(section, "cooldown", maxLevel);
        }

        SkillDefinition.TargetRule target = null;
        ConfigurationSection rawTarget = section.getConfigurationSection("target");
        if (rawTarget != null) {
            String side = rawTarget.getString("type", "");
            if (!side.equals("enemy") && !side.equals("ally")) throw new IllegalArgumentException("target.type은 enemy나 ally여야 합니다");
            double range = rawTarget.getDouble("range");
            if (range <= 0) throw new IllegalArgumentException("target.range는 0보다 커야 합니다");
            target = new SkillDefinition.TargetRule(side.equals("ally"), range, rawTarget.getBoolean("self", true));
        }

        String acquire = section.getString("acquire", category == SkillCategory.CLASS ? "auto" : "grant");
        if (!acquire.equals("auto") && !acquire.equals("grant")) throw new IllegalArgumentException("acquire는 auto나 grant여야 합니다");

        return new SkillDefinition(id, section.getString("name", id), category, type, icon,
                List.copyOf(section.getStringList("description")), List.copyOf(section.getMapList("conditions")),
                List.copyOf(section.getMapList("cast-conditions")), acquire.equals("auto"), section.getString("source", ""),
                maxLevel, kind, cooldown, target, Collections.unmodifiableMap(values), mythic,
                section.getBoolean("ignore-silence"), List.copyOf(effects));
    }

    private static PassiveEffect parseEffect(Map<?, ?> raw, Set<String> values, String mythic) {
        PassiveEffect.Kind kind = require(PassiveEffect.Kind.find(text(raw, "type")), "없는 effects.type입니다: " + text(raw, "type"));
        PassiveEffect.When when = null;
        if (kind == PassiveEffect.Kind.DAMAGE || kind == PassiveEffect.Kind.TRIGGER) {
            when = require(PassiveEffect.When.find(text(raw, "when"), kind), "없는 effects.when입니다: " + text(raw, "when"));
        }
        if (kind == PassiveEffect.Kind.TRIGGER && mythic == null) throw new IllegalArgumentException("trigger에는 mythic이 필요합니다");

        String value = reference(raw, "value", values);
        boolean needsValue = kind != PassiveEffect.Kind.TRIGGER && kind != PassiveEffect.Kind.SURVIVE;
        if (needsValue && value == null) throw new IllegalArgumentException("effects.value가 필요합니다");

        Stat stat = null;
        StatModifier.Type statType = StatModifier.Type.FLAT;
        if (kind == PassiveEffect.Kind.STAT) {
            stat = require(Stat.find(text(raw, "stat")), "없는 스탯입니다: " + text(raw, "stat"));
            if ("percent".equals(text(raw, "add"))) statType = StatModifier.Type.PERCENT;
        }
        String buff = text(raw, "buff");
        if (kind == PassiveEffect.Kind.BUFF_TIME && buff.isEmpty()) throw new IllegalArgumentException("effects.buff가 필요합니다");
        double limit = raw.get("limit") instanceof Number number ? number.doubleValue() : 0;
        return new PassiveEffect(kind, when, value, limit, buff, stat, statType,
                reference(raw, "chance", values), reference(raw, "cooldown", values));
    }

    /** 숫자이거나 values에 있는 이름이어야 한다. 적지 않았으면 null. */
    private static String reference(Map<?, ?> raw, String key, Set<String> values) {
        Object value = raw.get(key);
        if (value == null) return null;
        if (!(value instanceof Number) && !values.contains(value.toString())) {
            throw new IllegalArgumentException("values에 없는 수치입니다: " + value);
        }
        return value.toString();
    }

    private static String text(Map<?, ?> raw, String key) {
        Object value = raw.get(key);
        return value == null ? "" : value.toString();
    }

    private static <T> T require(T value, String message) {
        if (value == null) throw new IllegalArgumentException(message);
        return value;
    }

    /** MythicMobs에 있어야 하는 스킬 이름. */
    public Set<String> mythicNames() {
        Set<String> names = new HashSet<>();
        for (SkillDefinition skill : skills.values()) {
            if (skill.mythic() != null) names.add(skill.mythic());
        }
        return names;
    }
}
