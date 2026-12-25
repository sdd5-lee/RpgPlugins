package org.rpg.rpgItem.content;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgStat.api.DamageKind;
import org.rpg.rpgStat.api.Stat;

import java.util.List;

/** 설정값을 읽고 확인한다. 잘못된 값이면 이유를 담은 IllegalArgumentException을 던진다. */
public final class Yaml {

    private Yaml() {
    }

    /** 원본을 바꾸지 않고 고칠 수 있는 복사본. null이면 비어 있다. 목록은 나누어 쓰므로 고칠 때는 새 목록을 넣어야 한다. */
    public static ConfigurationSection copy(ConfigurationSection source) {
        ConfigurationSection copy = new YamlConfiguration();
        if (source != null) copyInto(source, copy);
        return copy;
    }

    public static void copyInto(ConfigurationSection source, ConfigurationSection target) {
        for (String key : source.getKeys(true)) {
            if (!source.isConfigurationSection(key)) target.set(key, source.get(key));
        }
    }

    static Stat stat(String text) {
        Stat stat = Stat.find(text);
        if (stat == null) throw new IllegalArgumentException("없는 스탯입니다: " + text);
        return stat;
    }

    static Material itemMaterial(ConfigurationSection section) {
        Material material = Material.matchMaterial(required(section, "material"));
        if (material == null || !material.isItem() || material.isAir()) {
            throw new IllegalArgumentException("없는 아이템 종류입니다: " + section.getString("material"));
        }
        return material;
    }

    static Grade grade(ConfigurationSection section, String key) {
        Grade grade = Grade.find(required(section, key));
        if (grade == null) throw new IllegalArgumentException("없는 등급입니다: " + section.getString(key));
        return grade;
    }

    static DamageKind damageKind(String text) {
        DamageKind kind = DamageKind.find(text);
        if (kind == null) throw new IllegalArgumentException("피해 종류는 physical이나 magic이어야 합니다: " + text);
        return kind;
    }

    static String model(ConfigurationSection section) {
        String model = section.getString("model");
        if (model == null || model.isBlank()) return null;
        if (NamespacedKey.fromString(model) == null) throw new IllegalArgumentException("model 형식이 잘못되었습니다: " + model);
        return model;
    }

    static String required(ConfigurationSection section, String key) {
        String value = section.getString(key);
        if (value == null || value.isBlank()) throw new IllegalArgumentException(key + "가 없습니다");
        return value;
    }

    static double atLeastZero(ConfigurationSection section, String key, double fallback) {
        double value = section.getDouble(key, fallback);
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException(key + "는 0 이상이어야 합니다");
        return value;
    }

    static String text(ConfigurationSection section, String key, String fallback) {
        return color(section.getString(key, fallback));
    }

    static List<String> lines(ConfigurationSection section, String key) {
        return section.getStringList(key).stream().map(Yaml::color).toList();
    }

    static String color(String text) {
        return text.replace('&', '§');
    }
}
