package org.rpg.rpgClass.core;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.GeneralStat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * config.yml과 classes.yml. 하나라도 잘못되면 어디가 틀렸는지 적은 {@link IllegalArgumentException}을 던진다.
 * 잘못된 직업만 빼고 켜면 그 직업인 유저가 직업을 잃은 것처럼 보이므로 전부 거절한다.
 */
public final class ClassConfig {

    /** 직업 고르기 창의 한 줄에 들어가는 수. */
    public static final int MAX_CLASSES = 9;

    private record Area(String world, double[] from, double[] to) {
        boolean contains(Location at) {
            if (at.getWorld() == null || !at.getWorld().getName().equals(world)) return false;
            double[] point = {at.getX(), at.getY(), at.getZ()};
            for (int i = 0; i < 3; i++) {
                // 끝 칸까지 포함한다
                if (point[i] < Math.min(from[i], to[i]) || point[i] >= Math.max(from[i], to[i]) + 1) return false;
            }
            return true;
        }
    }

    final int freeChangeMaxLevel;
    private final List<Area> townAreas = new ArrayList<>();
    /** 0번이 2단계. */
    private final List<StageRule> stages = new ArrayList<>();
    private final Map<String, ClassDefinition> classes = new LinkedHashMap<>();

    public ClassConfig(ConfigurationSection config, ConfigurationSection classFile) {
        freeChangeMaxLevel = config.getInt("free-change-max-level", 29);
        for (Map<?, ?> raw : config.getMapList("town-areas")) {
            townAreas.add(at("town-areas", () -> area(raw)));
        }
        ConfigurationSection stageSection = config.getConfigurationSection("stages");
        int count = stageSection == null ? 0 : stageSection.getKeys(false).size();
        for (int stage = 2; stage < 2 + count; stage++) {
            int number = stage;
            stages.add(at("stages의 " + stage, () -> stage(number, stageSection.getConfigurationSection(String.valueOf(number)))));
        }
        for (String id : classFile.getKeys(false)) {
            classes.put(id, at("classes.yml의 " + id, () -> definition(id, classFile.getConfigurationSection(id))));
        }
        if (classes.isEmpty() || classes.size() > MAX_CLASSES) {
            throw new IllegalArgumentException("classes.yml: 직업은 1개부터 " + MAX_CLASSES + "개까지 넣을 수 있습니다");
        }
    }

    // ==========================================
    // 읽기
    // ==========================================

    private interface Reader<T> {
        T read();
    }

    private static <T> T at(String place, Reader<T> reader) {
        try {
            return reader.read();
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(place + ": " + e.getMessage(), e);
        }
    }

    private static Area area(Map<?, ?> raw) {
        if (raw.get("world") == null) throw new IllegalArgumentException("world가 없습니다");
        return new Area(raw.get("world").toString(), point(raw.get("from")), point(raw.get("to")));
    }

    private static double[] point(Object raw) {
        if (raw instanceof List<?> list && list.size() == 3 && list.stream().allMatch(Number.class::isInstance)) {
            return list.stream().mapToDouble(value -> ((Number) value).doubleValue()).toArray();
        }
        throw new IllegalArgumentException("from과 to는 [x, y, z]로 적어야 합니다");
    }

    private static StageRule stage(int stage, ConfigurationSection section) {
        if (section == null) throw new IllegalArgumentException("단계 번호는 2부터 이어져야 합니다");
        int level = section.getInt("level");
        if (level < 1) throw new IllegalArgumentException("level에는 1 이상의 숫자가 필요합니다");
        String broadcast = section.getString("broadcast");
        return new StageRule(stage, level, section.getBoolean("ascend"), section.getBoolean("auto"),
                broadcast == null || broadcast.isBlank() ? null : ChatColor.translateAlternateColorCodes('&', broadcast), List.copyOf(section.getMapList("conditions")));
    }

    private ClassDefinition definition(String id, ConfigurationSection section) {
        if (section == null) throw new IllegalArgumentException("형식이 잘못되었습니다");
        List<String> titles = section.getStringList("titles");
        if (titles.isEmpty()) throw new IllegalArgumentException("titles에는 이름이 하나 이상 필요합니다");
        String iconName = section.getString("icon", "");
        Material icon = Material.matchMaterial(iconName);
        if (icon == null || !icon.isItem() || icon.isAir()) throw new IllegalArgumentException("icon에 쓸 수 없는 아이템입니다: " + iconName);
        String statName = section.getString("stat", "");
        GeneralStat stat = GeneralStat.find(statName);
        if (stat == null) throw new IllegalArgumentException("stat에 없는 스탯입니다: " + statName);

        String damage = section.getString("damage", "-");
        String nextName = section.getString("next-stat", "");
        GeneralStat next = nextName.isBlank() ? nextStat(stat, damage) : GeneralStat.find(nextName);
        if (next == null) throw new IllegalArgumentException("next-stat에 없는 스탯입니다: " + nextName);

        Map<DetailStat, Double> bonus = new EnumMap<>(DetailStat.class);
        ConfigurationSection bonusSection = section.getConfigurationSection("bonus");
        if (bonusSection != null) {
            for (String key : bonusSection.getKeys(false)) {
                DetailStat detail = DetailStat.find(key);
                if (detail == null) throw new IllegalArgumentException("bonus에 없는 스탯입니다: " + key);
                if (!(bonusSection.get(key) instanceof Number amount)) throw new IllegalArgumentException("bonus의 " + key + "에는 숫자가 필요합니다");
                bonus.put(detail, amount.doubleValue());
            }
        }
        return new ClassDefinition(id, List.copyOf(titles), icon, List.copyOf(section.getStringList("description")),
                damage, stat, next, bonus, section.getString("weapon-name", "-"),
                Set.copyOf(section.getStringList("weapon-types")),
                section.getStringList("vanilla-weapons").stream().map(name -> name.toUpperCase(Locale.ROOT)).toList(),
                List.copyOf(section.getMapList("first-rewards")));
    }

    /** 따로 정하지 않았으면 피해를 올리는 스탯. 특화 스탯이 이미 그것이면 버티기 위한 체력. */
    private static GeneralStat nextStat(GeneralStat stat, String damage) {
        GeneralStat power = damage.contains("마법") ? GeneralStat.WISDOM : GeneralStat.STRENGTH;
        return power == stat ? GeneralStat.VITALITY : power;
    }

    // ==========================================
    // 찾기
    // ==========================================

    public Collection<ClassDefinition> classes() {
        return classes.values();
    }

    /** id로 찾는다. 없으면 null. */
    public ClassDefinition get(String id) {
        return classes.get(id);
    }

    /** id나 이름으로 찾는다. 없으면 null. */
    public ClassDefinition find(String text) {
        for (ClassDefinition definition : classes.values()) {
            if (definition.id().equalsIgnoreCase(text) || definition.name().equals(text)) return definition;
        }
        return null;
    }

    public int maxStage() {
        return stages.size() + 1;
    }

    public List<StageRule> stages() {
        return stages;
    }

    /** 그 단계로 가는 규칙. 1단계이거나 없는 단계면 null. */
    public StageRule stage(int stage) {
        return stage < 2 || stage > maxStage() ? null : stages.get(stage - 2);
    }

    /** 구역을 하나도 정하지 않았으면 어디서나 된다. */
    boolean isTown(Location at) {
        return townAreas.isEmpty() || townAreas.stream().anyMatch(area -> area.contains(at));
    }
}
