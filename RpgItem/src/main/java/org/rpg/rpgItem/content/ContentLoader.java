package org.rpg.rpgItem.content;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.DropStat;
import org.rpg.rpgStat.api.Stat;
import org.rpg.rpgStat.api.StatModifier;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 설정 파일을 읽는다. 파일 자체가 깨졌으면 예외를 던지고,
 * 항목 하나가 잘못됐으면 그 항목만 빼고 이유를 로그에 남긴다.
 */
public final class ContentLoader {

    private static final List<String> ROMAN = List.of("I", "II", "III", "IV", "V");
    private static final Pattern ID = Pattern.compile("[a-z0-9_-]+");

    private final Path folder;
    private final Logger logger;
    private int problems;

    private final Map<Grade, GradeRule> grades = new EnumMap<>(Grade.class);
    private final Map<String, WeaponType> weaponTypes = new LinkedHashMap<>();
    private final Map<String, Forge> forges = new LinkedHashMap<>();
    private final Map<String, OptionDef> options = new LinkedHashMap<>();
    private final Map<String, EffectDef> effects = new LinkedHashMap<>();
    private final Map<String, ItemDef> items = new LinkedHashMap<>();

    public ContentLoader(Path folder, Logger logger) {
        this.folder = folder;
        this.logger = logger;
    }

    /** 장비, 재료, 룬의 이름으로 쓸 수 있는지. 영어 소문자, 숫자, -, _만 된다. */
    public static boolean isValidId(String id) {
        return ID.matcher(id).matches();
    }

    /** 잘못된 항목의 수. */
    public int problems() {
        return problems;
    }

    public Content load(Collection<ItemDef.MaterialItem> customMaterials) throws IOException, InvalidConfigurationException {
        YamlConfiguration config = read(folder.resolve("config.yml"));
        for (String name : config.getStringList("forges")) forges.put(name, new Forge(name, false));
        for (String name : config.getStringList("exchange-forges")) forges.put(name, new Forge(name, true));
        loadGrades(config);
        each(config, "config.yml", "weapon-types", (id, section) -> weaponTypes.put(id, new WeaponType(id,
                text(section, "name", id), damageKind(section.getString("damage-kind", "physical")),
                atLeastZero(section, "attack-speed", 0), section.getBoolean("ranged"))));

        each(read(folder.resolve("options.yml")), "options.yml", null, (id, section) -> options.put(id, option(id, section)));
        each(read(folder.resolve("effects.yml")), "effects.yml", null, (id, section) -> effects.put(id, effect(id, section)));

        customMaterials.forEach(material -> items.put(material.id(), material));
        each(read(folder.resolve("materials.yml")), "materials.yml", null, (id, section) -> addItem(material(id, section)));
        each(read(folder.resolve("runes.yml")), "runes.yml", null, this::addRunes);
        for (Path file : equipmentFiles()) {
            each(read(file), folder.relativize(file).toString(), null, (id, section) -> addItem(equipment(id, section)));
        }

        return new Content(Map.copyOf(grades), weaponTypes, forges, options, effects, items,
                Math.clamp(config.getDouble("option-roll-min", 0.5), 0, 1),
                Math.clamp(config.getDouble("ranged-melee-multiplier", 0.3), 0, 1),
                Math.max(1, config.getInt("shard-exchange-amount", 10)),
                Math.clamp(config.getDouble("dismantle-recipe-rate", 0.2), 0, 1));
    }

    // ---- 파일 ----

    private static YamlConfiguration read(Path file) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (InvalidConfigurationException e) {
            throw new InvalidConfigurationException(file.getFileName() + ": " + e.getMessage(), e);
        }
        return yaml;
    }

    private List<Path> equipmentFiles() throws IOException {
        try (Stream<Path> files = Files.walk(folder.resolve("equipment"))) {
            return files.filter(file -> Files.isRegularFile(file) && file.toString().endsWith(".yml")).sorted().toList();
        }
    }

    private interface Reader {
        void read(String id, ConfigurationSection section);
    }

    private void each(ConfigurationSection root, String file, String path, Reader reader) {
        ConfigurationSection parent = path == null ? root : root.getConfigurationSection(path);
        if (parent == null) {
            problem(file, path, "항목이 없습니다");
            return;
        }
        for (String id : parent.getKeys(false)) {
            try {
                ConfigurationSection section = parent.getConfigurationSection(id);
                if (section == null) throw new IllegalArgumentException("값이 비어 있습니다");
                if (!isValidId(id)) throw new IllegalArgumentException("이름에는 영어 소문자, 숫자, -, _만 쓸 수 있습니다");
                reader.read(id, section);
            } catch (IllegalArgumentException e) {
                problem(file, id, e.getMessage());
            }
        }
    }

    private void problem(String file, String id, String reason) {
        problems++;
        logger.warning("[" + file + "] " + id + ": " + reason + ". 이 항목은 쓰지 않습니다.");
    }

    private void addItem(ItemDef item) {
        if (items.putIfAbsent(item.id(), item) != null) throw new IllegalArgumentException("이름이 다른 아이템과 겹칩니다");
    }

    // ---- config.yml ----

    private void loadGrades(ConfigurationSection config) {
        for (Grade grade : Grade.values()) {
            ConfigurationSection section = config.getConfigurationSection("grades." + grade.id());
            if (section == null) {
                problem("config.yml", "grades." + grade.id(), "등급이 없어 기본값을 씁니다");
                section = new YamlConfiguration();
            }
            Set<String> gradeForges = new LinkedHashSet<>(section.getStringList("forges"));
            for (String forge : gradeForges) {
                if (!forges.containsKey(forge)) problem("config.yml", "grades." + grade.id(), "없는 대장간입니다: " + forge);
            }
            grades.put(grade, new GradeRule(text(section, "name", grade.id()), color(section.getString("color", "&f")),
                    Math.max(0, section.getInt("options")), section.getDouble("option-multiplier", 1),
                    Math.max(0, section.getInt("rune-slots")), Set.copyOf(gradeForges),
                    section.getDouble("dismantle.money"), section.getDouble("dismantle.money-per-level")));
        }
    }

    // ---- 항목 ----

    private static OptionDef option(String id, ConfigurationSection section) {
        double weight = section.getDouble("weight", 1);
        if (weight <= 0) throw new IllegalArgumentException("weight는 0보다 커야 합니다");
        return new OptionDef(id, stat(required(section, "stat")),
                "percent".equalsIgnoreCase(section.getString("type")) ? StatModifier.Type.PERCENT : StatModifier.Type.FLAT,
                section.getDouble("base"), section.getDouble("per-level"), weight,
                section.contains("min-grade") ? grade(section, "min-grade") : Grade.COMMON, slots(section, "slots"));
    }

    private static EffectDef effect(String id, ConfigurationSection section) {
        String trigger = required(section, "trigger");
        if (!EffectDef.TRIGGERS.contains(trigger)) throw new IllegalArgumentException("없는 trigger입니다: " + trigger);
        List<EffectDef.Action> actions = new ArrayList<>();
        for (Map<?, ?> raw : section.getMapList("actions")) actions.add(action(raw));
        if (actions.isEmpty()) throw new IllegalArgumentException("actions가 비어 있습니다");
        return new EffectDef(id, text(section, "name", id), lines(section, "description"), trigger,
                section.getDouble("chance", 100), atLeastZero(section, "cooldown", 0),
                section.getDouble("self-health-below", 100), section.getDouble("target-health-below", 100), List.copyOf(actions));
    }

    private static EffectDef.Action action(Map<?, ?> raw) {
        String type = String.valueOf(raw.get("type"));
        return switch (type) {
            case "damage" -> new EffectDef.Damage(positive(raw, "power"),
                    raw.get("kind") == null ? null : damageKind(string(raw, "kind")), number(raw, "radius", 0).doubleValue(),
                    !"self".equals(raw.get("center")));
            case "buff" -> new EffectDef.Buff(string(raw, "buff"), Math.clamp(number(raw, "tier", 1).intValue(), 1, 3),
                    number(raw, "seconds", 0).doubleValue(), "target".equals(raw.get("target")));
            case "heal" -> new EffectDef.Heal(positive(raw, "percent"));
            case "mark" -> new EffectDef.Mark(string(raw, "mark"), positive(raw, "seconds"));
            case "sound" -> new EffectDef.PlaySound(string(raw, "sound"),
                    number(raw, "volume", 1).floatValue(), number(raw, "pitch", 1).floatValue());
            case "particle" -> new EffectDef.ShowParticle(particle(string(raw, "particle")), number(raw, "count", 20).intValue());
            default -> throw new IllegalArgumentException("없는 action입니다: " + type);
        };
    }

    private static Particle particle(String text) {
        Particle particle;
        try {
            particle = Particle.valueOf(text.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("없는 파티클입니다: " + text);
        }
        if (particle.getDataType() != Void.class) throw new IllegalArgumentException("색이나 블록을 정해야 하는 파티클은 쓸 수 없습니다: " + text);
        return particle;
    }

    private static ItemDef.MaterialItem material(String id, ConfigurationSection section) {
        return new ItemDef.MaterialItem(id, text(section, "name", id), itemMaterial(section),
                section.contains("grade") ? grade(section, "grade") : Grade.COMMON, lines(section, "lore"),
                model(section), section.getBoolean("glow"), section.getBoolean("boss-shard"), null);
    }

    /** 룬 하나를 I부터 V까지의 아이템으로 만든다. */
    private void addRunes(String kind, ConfigurationSection section) {
        Map<RuneTarget, String> enchants = new EnumMap<>(RuneTarget.class);
        for (RuneTarget target : RuneTarget.values()) {
            String enchant = section.getString("enchants." + target.id());
            if (enchant != null) enchants.put(target, enchant);
        }
        if (enchants.isEmpty()) throw new IllegalArgumentException("enchants가 비어 있습니다");
        List<Grade> tierGrades = List.of(Grade.COMMON, Grade.UNCOMMON, Grade.RARE, Grade.EPIC, Grade.LEGENDARY);
        for (int tier = 1; tier <= ItemDef.Rune.MAX_TIER; tier++) {
            addItem(new ItemDef.Rune(ItemDef.Rune.id(kind, tier), kind, tier, text(section, "name", kind) + " " + ROMAN.get(tier - 1),
                    itemMaterial(section), tierGrades.get(tier - 1), lines(section, "lore"), model(section),
                    section.getBoolean("glow"), Map.copyOf(enchants), slots(section, "armor-slots")));
        }
    }

    private ItemDef.Equipment equipment(String id, ConfigurationSection section) {
        Grade grade = grade(section, "grade");
        EquipSlot slot = EquipSlot.find(required(section, "slot"));
        if (slot == null) throw new IllegalArgumentException("없는 부위입니다: " + section.getString("slot"));

        String typeId = section.getString("weapon-type");
        WeaponType type = typeId == null ? null : weaponTypes.get(typeId);
        if (typeId != null && type == null) throw new IllegalArgumentException("없는 무기 종류입니다: " + typeId);
        if (slot == EquipSlot.MAINHAND && type == null) throw new IllegalArgumentException("무기에는 weapon-type이 있어야 합니다");

        List<EffectDef> unique = new ArrayList<>();
        for (String effectId : section.getStringList("effects")) {
            if (!effects.containsKey(effectId)) throw new IllegalArgumentException("없는 고유 효과입니다: " + effectId);
            unique.add(effects.get(effectId));
        }
        if (!unique.isEmpty() && !grade.hasUniqueEffect()) throw new IllegalArgumentException("고유 효과는 전설과 신화에만 넣을 수 있습니다");

        List<StatModifier> stats = stats(section);
        if (stats.stream().anyMatch(modifier -> modifier.stat() == DropStat.LUCK)) {
            throw new IllegalArgumentException("행운은 랜덤 옵션으로만 붙습니다");
        }
        int level = Math.max(1, section.getInt("level", 1));
        return new ItemDef.Equipment(id, text(section, "name", id), itemMaterial(section), grade, slot, type, level,
                Math.max(1, section.getInt("required-level", level)), stats, List.copyOf(unique), lines(section, "lore"), model(section),
                section.getBoolean("glow"));
    }

    // ---- 값 ----

    /** {@code {attack: 10, "defense%": 5}} 형식. 이름 뒤에 %를 붙이면 비율로 올린다. */
    private static List<StatModifier> stats(ConfigurationSection section) {
        ConfigurationSection raw = section.getConfigurationSection("stats");
        if (raw == null) return List.of();
        List<StatModifier> stats = new ArrayList<>();
        for (String key : raw.getKeys(false)) {
            if (!raw.isInt(key) && !raw.isDouble(key)) throw new IllegalArgumentException("숫자가 아닙니다: stats." + key);
            boolean percent = key.endsWith("%");
            Stat stat = stat(percent ? key.substring(0, key.length() - 1) : key);
            stats.add(percent ? StatModifier.percent(stat, raw.getDouble(key)) : StatModifier.flat(stat, raw.getDouble(key)));
        }
        return List.copyOf(stats);
    }

    private static Stat stat(String text) {
        Stat stat = Stat.find(text);
        if (stat == null) throw new IllegalArgumentException("없는 스탯입니다: " + text);
        return stat;
    }

    /** 적지 않으면 모든 부위. */
    private static Set<EquipSlot> slots(ConfigurationSection section, String key) {
        if (!section.contains(key)) return EnumSet.allOf(EquipSlot.class);
        Set<EquipSlot> slots = EnumSet.noneOf(EquipSlot.class);
        for (String text : section.getStringList(key)) {
            EquipSlot slot = EquipSlot.find(text);
            if (slot == null) throw new IllegalArgumentException("없는 부위입니다: " + text);
            slots.add(slot);
        }
        if (slots.isEmpty()) throw new IllegalArgumentException(key + "가 비어 있습니다");
        return slots;
    }

    private static Material itemMaterial(ConfigurationSection section) {
        Material material = Material.matchMaterial(required(section, "material"));
        if (material == null || !material.isItem() || material.isAir()) {
            throw new IllegalArgumentException("없는 아이템 종류입니다: " + section.getString("material"));
        }
        return material;
    }

    private static Grade grade(ConfigurationSection section, String key) {
        Grade grade = Grade.find(required(section, key));
        if (grade == null) throw new IllegalArgumentException("없는 등급입니다: " + section.getString(key));
        return grade;
    }

    private static DamageKind damageKind(String text) {
        DamageKind kind = DamageKind.find(text);
        if (kind == null) throw new IllegalArgumentException("피해 종류는 physical이나 magic이어야 합니다: " + text);
        return kind;
    }

    private static String model(ConfigurationSection section) {
        String model = section.getString("model");
        if (model != null && NamespacedKey.fromString(model) == null) throw new IllegalArgumentException("model 형식이 잘못되었습니다: " + model);
        return model;
    }

    private static String required(ConfigurationSection section, String key) {
        String value = section.getString(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException(key + "가 없습니다");
        return value;
    }

    private static double atLeastZero(ConfigurationSection section, String key, double fallback) {
        double value = section.getDouble(key, fallback);
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException(key + "는 0 이상이어야 합니다");
        return value;
    }

    private static String text(ConfigurationSection section, String key, String fallback) {
        return color(section.getString(key, fallback));
    }

    private static List<String> lines(ConfigurationSection section, String key) {
        return section.getStringList(key).stream().map(ContentLoader::color).toList();
    }

    private static String color(String text) {
        return text.replace('&', '§');
    }

    private static String string(Map<?, ?> raw, String key) {
        if (raw.get(key) instanceof String text && !text.isBlank()) return text;
        throw new IllegalArgumentException(raw.get("type") + "에 " + key + "가 없습니다");
    }

    private static Number number(Map<?, ?> raw, String key, Number fallback) {
        return raw.get(key) instanceof Number number ? number : fallback;
    }

    private static double positive(Map<?, ?> raw, String key) {
        double value = number(raw, key, 0).doubleValue();
        if (value <= 0) throw new IllegalArgumentException(raw.get("type") + "의 " + key + "는 0보다 커야 합니다");
        return value;
    }
}
