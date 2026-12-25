package org.rpg.rpgSkill.skill;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Map;
import java.util.TreeMap;

/** 스킬 레벨에 따라 바뀌는 수치. */
public final class LevelValue {

    private final double start;
    private final double perLevel;
    /** 이 레벨부터 쓰는 값. 비어 있으면 start와 perLevel로 계산한다. */
    private final TreeMap<Integer, Double> steps;

    private LevelValue(double start, double perLevel, TreeMap<Integer, Double> steps) {
        this.start = start;
        this.perLevel = perLevel;
        this.steps = steps;
    }

    public static LevelValue fixed(double value) {
        return new LevelValue(value, 0, new TreeMap<>());
    }

    /** 적어 둔 레벨부터 다음 레벨 전까지 같은 값. */
    public static LevelValue steps(Map<Integer, Double> steps) {
        return new LevelValue(0, 0, new TreeMap<>(steps));
    }

    public double at(int level) {
        if (steps.isEmpty()) return start + perLevel * (level - 1);
        Map.Entry<Integer, Double> step = steps.floorEntry(level);
        return (step == null ? steps.firstEntry() : step).getValue();
    }

    /**
     * 숫자 하나, {@code {start, per-level}}, {@code {start, end}}, {@code {steps: {레벨: 값}}} 중 하나를 읽는다.
     *
     * @throws IllegalArgumentException 형식이 틀렸을 때
     */
    static LevelValue parse(ConfigurationSection parent, String key, int maxLevel) {
        if (parent.isInt(key) || parent.isDouble(key)) return fixed(parent.getDouble(key));
        ConfigurationSection section = parent.getConfigurationSection(key);
        if (section == null) throw new IllegalArgumentException(key + "의 형식이 올바르지 않습니다");

        ConfigurationSection rawSteps = section.getConfigurationSection("steps");
        if (rawSteps != null) {
            TreeMap<Integer, Double> steps = new TreeMap<>();
            for (String level : rawSteps.getKeys(false)) {
                try {
                    steps.put(Integer.parseInt(level), number(rawSteps, level));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException(key + ".steps의 레벨이 숫자가 아닙니다: " + level);
                }
            }
            if (steps.isEmpty()) throw new IllegalArgumentException(key + ".steps가 비어 있습니다");
            return new LevelValue(0, 0, steps);
        }

        double start = number(section, "start");
        if (section.contains("end")) {
            return new LevelValue(start, maxLevel <= 1 ? 0 : (number(section, "end") - start) / (maxLevel - 1), new TreeMap<>());
        }
        return new LevelValue(start, section.contains("per-level") ? number(section, "per-level") : 0, new TreeMap<>());
    }

    private static double number(ConfigurationSection section, String key) {
        if (!section.isInt(key) && !section.isDouble(key)) {
            throw new IllegalArgumentException(section.getName() + "." + key + "가 숫자가 아닙니다");
        }
        return section.getDouble(key);
    }
}
