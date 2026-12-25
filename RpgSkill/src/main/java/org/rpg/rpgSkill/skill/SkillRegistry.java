package org.rpg.rpgSkill.skill;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.Stat;
import org.rpg.rpgStat.api.StatModifier;

import java.io.IOException;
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
import java.util.function.BiConsumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** skills 폴더의 모든 스킬. 잘못된 스킬은 그 스킬만 뺀다. */
public final class SkillRegistry {

    /** 대상까지의 거리를 적지 않았을 때(칸). */
    public static final double DEFAULT_RANGE = 5;
    private static final Pattern ID = Pattern.compile("[\\p{Ll}\\p{Lo}\\p{N}_-]+");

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

    public static List<Path> files(Path folder) throws IOException {
        try (Stream<Path> walk = Files.walk(folder)) {
            return walk.filter(path -> path.getFileName().toString().endsWith(".yml")).sorted().toList();
        }
    }

    /**
     * @param files    파일 이름과 내용
     * @param problems 건너뛴 스킬이 있는 파일의 이름과 이유를 받는다
     */
    public static SkillRegistry read(Map<String, ConfigurationSection> files, int defaultMaxLevel, LevelValue defaultTier,
                                     BiConsumer<String, String> problems) {
        Map<String, SkillDefinition> skills = new LinkedHashMap<>();
        files.forEach((file, yaml) -> {
            for (String id : yaml.getKeys(false)) {
                try {
                    ConfigurationSection section = yaml.getConfigurationSection(id);
                    if (section == null) throw new IllegalArgumentException("내용이 없습니다");
                    if (skills.containsKey(id)) throw new IllegalArgumentException("같은 이름의 스킬이 이미 있습니다");
                    skills.put(id, parse(id, section, defaultMaxLevel, defaultTier));
                } catch (IllegalArgumentException e) {
                    problems.accept(file, "스킬을 건너뜁니다: " + file + "의 " + id + " - " + e.getMessage());
                }
            }
        });
        return new SkillRegistry(skills);
    }

    private static SkillDefinition parse(String id, ConfigurationSection section, int defaultMaxLevel, LevelValue defaultTier) {
        if (!ID.matcher(id).matches()) throw new IllegalArgumentException("이름에는 한글, 소문자, 숫자, -, _만 쓸 수 있습니다");
        SkillCategory category = require(SkillCategory.find(section.getString("category")), "category는 class, common, hidden 중 하나여야 합니다");
        SkillType type = require(SkillType.find(section.getString("type")), "type은 attack, buff, passive 중 하나여야 합니다");
        String iconName = section.getString("icon", "BOOK");
        Material icon = Material.matchMaterial(iconName);
        if (icon == null || !icon.isItem() || icon.isAir()) throw new IllegalArgumentException("없는 아이템입니다: " + iconName);
        int maxLevel = section.getInt("max-level", defaultMaxLevel);
        if (maxLevel < 1) throw new IllegalArgumentException("max-level은 1 이상이어야 합니다");

        int level = section.getInt("level", 1);
        if (level < 1) throw new IllegalArgumentException("level은 1 이상이어야 합니다");

        String kindName = section.getString("kind", "higher");
        DamageKind kind = DamageKind.find(kindName);
        if (kind == null && !kindName.equals("higher")) throw new IllegalArgumentException("kind는 physical, magic, higher 중 하나여야 합니다");

        Map<String, LevelValue> values = new LinkedHashMap<>();
        values.put(SkillDefinition.TIER, defaultTier);
        ConfigurationSection rawValues = section.getConfigurationSection("values");
        if (rawValues != null) {
            for (String key : rawValues.getKeys(false)) values.put(key, LevelValue.parse(rawValues, key, maxLevel));
        }

        String mythic = section.getString("mythic", "").isBlank() ? null : section.getString("mythic");
        List<PassiveEffect> effects = new ArrayList<>();
        for (Map<?, ?> raw : section.getMapList("effects")) effects.add(parseEffect(raw, values.keySet(), mythic));

        LevelValue cooldown = LevelValue.fixed(0);
        if (type != SkillType.PASSIVE) {
            if (mythic == null) throw new IllegalArgumentException("mythic에 MythicMobs 스킬 이름을 적어야 합니다");
            if (!effects.isEmpty()) throw new IllegalArgumentException("패시브 효과(effects)는 패시브에만 쓸 수 있습니다. 먼저 모두 지워 주세요");
            cooldown = LevelValue.parse(section, "cooldown", maxLevel);
        }

        SkillDefinition.TargetRule target = null;
        ConfigurationSection rawTarget = section.getConfigurationSection("target");
        if (rawTarget != null) {
            String side = rawTarget.getString("type", "");
            if (!side.equals("enemy") && !side.equals("ally") && !side.equals("none")) {
                throw new IllegalArgumentException("target.type은 enemy, ally, none 중 하나여야 합니다");
            }
            double range = rawTarget.getDouble("range", DEFAULT_RANGE);
            if (range <= 0) throw new IllegalArgumentException("target.range는 0보다 커야 합니다");
            if (!side.equals("none")) target = new SkillDefinition.TargetRule(side.equals("ally"), range, rawTarget.getBoolean("self", true));
        }

        String acquire = section.getString("acquire", category == SkillCategory.CLASS ? "auto" : "grant");
        if (!acquire.equals("auto") && !acquire.equals("grant")) throw new IllegalArgumentException("acquire는 auto나 grant여야 합니다");

        return new SkillDefinition(id, section.getString("name", id), category, type, icon,
                List.copyOf(section.getStringList("description")), level, List.copyOf(section.getMapList("conditions")),
                List.copyOf(section.getMapList("cast-conditions")), acquire.equals("auto"), section.getString("source", ""),
                maxLevel, kind, cooldown, target, Collections.unmodifiableMap(values), mythic,
                section.getBoolean("ignore-silence"), section.getBoolean("heal"), List.copyOf(effects));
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
        if (value == null || value.toString().isBlank()) return null;
        if (!(value instanceof Number) && !values.contains(value.toString())) {
            try {
                Double.parseDouble(value.toString()); // 게임 안에서 채팅으로 적은 숫자
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("수치에 없는 이름입니다: " + value, e);
            }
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
