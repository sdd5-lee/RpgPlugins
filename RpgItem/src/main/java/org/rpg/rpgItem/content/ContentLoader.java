package org.rpg.rpgItem.content;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgStat.api.StatModifier;

import java.util.Collection;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** 설정 파일의 내용을 장비, 재료, 룬으로 바꾼다. 항목 하나가 잘못됐으면 그 항목만 빼고 이유를 남긴다. */
public final class ContentLoader {

    private static final List<String> ROMAN = List.of("I", "II", "III", "IV", "V");
    private static final Pattern ID = Pattern.compile("[a-z0-9_-]+");

    /**
     * 읽을 내용.
     *
     * @param equipment       equipment 폴더의 파일마다 내용
     * @param customMaterials 게임에서 등록한 재료
     * @param customEquipment 게임에서 만들거나 고친 장비. equipment 폴더의 같은 이름보다 먼저 쓴다
     */
    public record Sources(ConfigurationSection config, ConfigurationSection options, ConfigurationSection effects,
                          ConfigurationSection materials, ConfigurationSection runes, Map<String, ? extends ConfigurationSection> equipment,
                          Collection<ItemDef.MaterialItem> customMaterials, ConfigurationSection customEquipment) {
    }

    private final Map<String, String> buffNames;
    private final Set<String> problems = new LinkedHashSet<>();

    private final Map<Grade, GradeRule> grades = new EnumMap<>(Grade.class);
    private final Map<String, WeaponType> weaponTypes = new LinkedHashMap<>();
    private final Map<String, Forge> forges = new LinkedHashMap<>();
    private final Map<String, OptionDef> options = new LinkedHashMap<>();
    private final Map<String, EffectDef> effects = new LinkedHashMap<>();
    private final Map<String, ItemDef> items = new LinkedHashMap<>();
    private final Map<String, ConfigurationSection> effectSources = new LinkedHashMap<>();
    private final Map<String, ConfigurationSection> equipmentSources = new LinkedHashMap<>();
    private final Map<String, ConfigurationSection> fileEquipment = new LinkedHashMap<>();

    /** @param buffNames RpgStat 효과의 이름과 표시 이름 */
    public ContentLoader(Map<String, String> buffNames) {
        this.buffNames = buffNames;
    }

    /** 장비, 재료, 룬의 이름으로 쓸 수 있는지. 영어 소문자, 숫자, -, _만 된다. */
    public static boolean isValidId(String id) {
        return ID.matcher(id).matches();
    }

    /** 잘못된 곳. */
    public Set<String> problems() {
        return problems;
    }

    public Content load(Sources sources) {
        ConfigurationSection config = sources.config();
        for (String name : config.getStringList("forges")) forges.put(name, new Forge(name, false));
        for (String name : config.getStringList("exchange-forges")) forges.put(name, new Forge(name, true));
        loadGrades(config);
        each(Yaml.copy(config.getConfigurationSection("weapon-types")), "config.yml", (id, section) -> weaponTypes.put(id, new WeaponType(id,
                Yaml.text(section, "name", id), Yaml.damageKind(section.getString("damage-kind", "physical")),
                Yaml.atLeastZero(section, "attack-speed", 0), section.getBoolean("ranged"))));

        each(sources.options(), "options.yml", (id, section) -> options.put(id, option(id, section)));
        EffectParser effectParser = new EffectParser(buffNames, Math.max(0, config.getDouble("command-min-cooldown", 1)));
        each(sources.effects(), "effects.yml", (id, section) -> {
            effects.put(id, effectParser.parse(id, section));
            effectSources.put(id, section);
        });

        sources.customMaterials().forEach(material -> items.put(material.id(), material));
        each(sources.materials(), "materials.yml", (id, section) -> addItem(material(id, section)));
        each(sources.runes(), "runes.yml", this::addRunes);
        EquipmentParser equipmentParser = new EquipmentParser(weaponTypes, effects, effectParser);
        each(sources.customEquipment(), "custom-equipment.yml", (id, section) -> addEquipment(equipmentParser.parse(id, section), section));
        Set<String> edited = Set.copyOf(equipmentSources.keySet());
        sources.equipment().forEach((file, content) -> each(content, file, (id, section) -> {
            if (fileEquipment.putIfAbsent(id, section) != null) throw new IllegalArgumentException("이름이 다른 장비와 겹칩니다");
            if (!edited.contains(id)) addEquipment(equipmentParser.parse(id, section), section);
        }));

        return new Content(Map.copyOf(grades), weaponTypes, forges, options, effects, items,
                Math.clamp(config.getDouble("option-roll-min", 0.5), 0, 1),
                Math.clamp(config.getDouble("ranged-melee-multiplier", 0.3), 0, 1),
                Math.max(1, config.getInt("shard-exchange-amount", 10)),
                Math.clamp(config.getDouble("dismantle-recipe-rate", 0.2), 0, 1),
                Math.max(1, config.getDouble("click-range", 10)), config.getBoolean("log-commands", true),
                new EditSource(equipmentSources, effectSources, fileEquipment, equipmentParser));
    }

    // ---- 항목마다 ----

    private interface Reader {
        void read(String id, ConfigurationSection section);
    }

    private void each(ConfigurationSection parent, String file, Reader reader) {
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
        problems.add(file + "의 " + id + ": " + reason);
    }

    private void addItem(ItemDef item) {
        if (items.putIfAbsent(item.id(), item) != null) throw new IllegalArgumentException("이름이 다른 아이템과 겹칩니다");
    }

    private void addEquipment(ItemDef.Equipment item, ConfigurationSection source) {
        addItem(item);
        equipmentSources.put(item.id(), source);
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
            grades.put(grade, new GradeRule(Yaml.text(section, "name", grade.id()), Yaml.color(section.getString("color", "&f")),
                    Math.max(0, section.getInt("options")), section.getDouble("option-multiplier", 1),
                    Math.max(0, section.getInt("rune-slots")), Set.copyOf(gradeForges),
                    section.getDouble("dismantle.money"), section.getDouble("dismantle.money-per-level")));
        }
    }

    // ---- 다른 파일 ----

    private static OptionDef option(String id, ConfigurationSection section) {
        double weight = section.getDouble("weight", 1);
        if (weight <= 0) throw new IllegalArgumentException("weight는 0보다 커야 합니다");
        return new OptionDef(id, Yaml.stat(Yaml.required(section, "stat")),
                "percent".equalsIgnoreCase(section.getString("type")) ? StatModifier.Type.PERCENT : StatModifier.Type.FLAT,
                section.getDouble("base"), section.getDouble("per-level"), weight,
                section.contains("min-grade") ? Yaml.grade(section, "min-grade") : Grade.COMMON, slots(section, "slots"));
    }

    private static ItemDef.MaterialItem material(String id, ConfigurationSection section) {
        return new ItemDef.MaterialItem(id, Yaml.text(section, "name", id), Yaml.itemMaterial(section),
                section.contains("grade") ? Yaml.grade(section, "grade") : Grade.COMMON, Yaml.lines(section, "lore"),
                Yaml.model(section), section.getBoolean("glow"), section.getBoolean("boss-shard"), null);
    }

    /** 룬 하나를 I부터 V까지의 아이템으로 만든다. */
    private void addRunes(String kind, ConfigurationSection section) {
        Map<RuneTarget, String> enchants = new EnumMap<>(RuneTarget.class);
        for (RuneTarget target : RuneTarget.values()) {
            String enchant = section.getString("enchants." + target.id());
            if (enchant != null && !enchant.isBlank()) enchants.put(target, enchant);
        }
        if (enchants.isEmpty()) throw new IllegalArgumentException("enchants가 비어 있습니다");
        List<Grade> tierGrades = List.of(Grade.COMMON, Grade.UNCOMMON, Grade.RARE, Grade.EPIC, Grade.LEGENDARY);
        for (int tier = 1; tier <= ItemDef.Rune.MAX_TIER; tier++) {
            addItem(new ItemDef.Rune(ItemDef.Rune.id(kind, tier), kind, tier, Yaml.text(section, "name", kind) + " " + ROMAN.get(tier - 1),
                    Yaml.itemMaterial(section), tierGrades.get(tier - 1), Yaml.lines(section, "lore"), Yaml.model(section),
                    section.getBoolean("glow"), Map.copyOf(enchants), slots(section, "armor-slots")));
        }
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
}
