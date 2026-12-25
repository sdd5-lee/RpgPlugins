package org.rpg.rpgDungeon.content;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.file.DefinitionStore;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgDungeon.look.Looks;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** 설정 값을 읽으면서 검사한다. 잘못된 값이면 IllegalArgumentException. */
final class Yaml {

    static final int SECOND = 20;

    private Yaml() {
    }

    // ==========================================
    // 글자
    // ==========================================

    static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    /** {@code &a} 같은 색도 바꾼다. */
    static String text(ConfigurationSection section, String key) {
        String text = section.getString(key, "");
        if (text.isBlank()) throw new IllegalArgumentException(key + "이(가) 비어 있습니다");
        return color(text);
    }

    static List<String> lines(ConfigurationSection section, String key) {
        return section.getStringList(key).stream().map(Yaml::color).toList();
    }

    /** 적지 않았거나 비어 있으면 null. */
    static String optional(ConfigurationSection section, String key) {
        String text = section.getString(key, "");
        return text.isBlank() ? null : text;
    }

    /** 이펙트의 이름. 적지 않았으면 기본 이펙트. */
    static String look(ConfigurationSection section) {
        String look = optional(section, "look");
        return look == null ? Looks.BASIC : look;
    }

    // ==========================================
    // 숫자
    // ==========================================

    static int whole(ConfigurationSection section, String key, int fallback, int min, int max) {
        if (!section.contains(key)) return fallback;
        if (!(section.get(key) instanceof Number value) || value.doubleValue() != value.intValue() || value.intValue() < min || value.intValue() > max) {
            throw new IllegalArgumentException(key + "에는 " + min + "부터 " + max + "까지의 정수가 필요합니다");
        }
        return value.intValue();
    }

    static double number(ConfigurationSection section, String key, double fallback, double min, double max) {
        if (!section.contains(key)) return fallback;
        if (!(section.get(key) instanceof Number value) || !(value.doubleValue() >= min && value.doubleValue() <= max)) {
            throw new IllegalArgumentException(key + "에는 " + Sections.number(min) + "부터 " + Sections.number(max) + "까지의 숫자가 필요합니다");
        }
        return value.doubleValue();
    }

    /** 초로 적은 값을 틱으로. */
    static int ticks(ConfigurationSection section, String key, double fallback, double max) {
        return (int) Math.round(number(section, key, fallback, 0, max) * SECOND);
    }

    /** {@code [최소, 최대]}. 숫자 하나만 적으면 둘이 같다. */
    static int[] range(ConfigurationSection section, String key, int low, int high, int min, int max) {
        Object raw = section.get(key);
        if (raw == null) return new int[]{low, high};
        List<?> values = raw instanceof List<?> list ? list : List.of(raw, raw);
        if (values.size() != 2 || !(values.get(0) instanceof Integer from) || !(values.get(1) instanceof Integer to) || from < min || to > max || from > to) {
            throw new IllegalArgumentException(key + "에는 [작은 수, 큰 수]가 필요합니다. " + min + "부터 " + max + "까지 쓸 수 있습니다");
        }
        return new int[]{from, to};
    }

    // ==========================================
    // 정해진 것 중 하나
    // ==========================================

    static Material material(ConfigurationSection section, String key, Material fallback) {
        String name = section.getString(key);
        if (name == null || name.isBlank()) return fallback;
        Material material = Material.matchMaterial(name);
        if (material == null || !material.isItem() || material.isAir()) throw new IllegalArgumentException("없는 아이템 종류입니다: " + name);
        return material;
    }

    static Material block(ConfigurationSection section, String key, Material fallback) {
        Material material = material(section, key, fallback);
        if (material != null && !material.isBlock()) throw new IllegalArgumentException("놓을 수 있는 블록이 아닙니다: " + material.name());
        return material;
    }

    /** 다른 항목의 이름. 적지 않았으면 null. */
    static String reference(ConfigurationSection section, String key, String what, DefinitionStore<?> store) {
        String id = optional(section, key);
        if (id != null && !store.exists(id)) throw new IllegalArgumentException("없는 " + what + "입니다: " + id);
        return id;
    }

    // ==========================================
    // 목록
    // ==========================================

    /** {@code {이름: 값}}의 목록. 그 밖의 것이 섞여 있으면 거절한다. */
    static <T> List<T> list(ConfigurationSection section, String key, Function<ConfigurationSection, T> read) {
        List<T> result = new ArrayList<>();
        for (Object raw : Sections.list(section, key)) {
            if (!(raw instanceof Map<?, ?> map)) throw new IllegalArgumentException(key + "의 형식이 잘못되었습니다: " + raw);
            result.add(read.apply(Sections.fromMap(map)));
        }
        return List.copyOf(result);
    }

    static ConditionSet conditions(RpgCoreApi core, List<?> raw) {
        return raw == null || raw.isEmpty() ? new ConditionSet(List.of()) : core.parseConditions(raw);
    }

    static RewardSet rewards(RpgCoreApi core, List<?> raw) {
        return raw == null || raw.isEmpty() ? new RewardSet(List.of()) : core.parseRewards(raw);
    }
}
