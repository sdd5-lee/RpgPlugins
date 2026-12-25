package org.rpg.rpgQuest.content;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.file.DefinitionStore;

import java.util.List;

/** 설정 값을 읽으면서 검사한다. 잘못된 값이면 IllegalArgumentException. */
final class Yaml {

    private Yaml() {
    }

    /** {@code &a} 같은 색도 바꾼다. */
    static String text(ConfigurationSection section, String key) {
        String text = section.getString(key, "");
        if (text.isBlank()) throw new IllegalArgumentException(key + "이(가) 비어 있습니다");
        return color(text);
    }

    static String color(String text) {
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    static List<String> lines(ConfigurationSection section, String key) {
        return section.getStringList(key).stream().map(Yaml::color).toList();
    }

    static int whole(ConfigurationSection section, String key, int fallback, int min, int max) {
        if (!section.contains(key)) return fallback;
        if (!(section.get(key) instanceof Integer value) || value < min || value > max) {
            throw new IllegalArgumentException(key + "에는 " + min + "부터 " + max + "까지의 정수가 필요합니다");
        }
        return value;
    }

    static Material icon(ConfigurationSection section, Material fallback) {
        String name = section.getString("icon");
        if (name == null) return fallback;
        Material material = Material.matchMaterial(name);
        if (material == null || !material.isItem() || material.isAir()) throw new IllegalArgumentException("없는 아이콘입니다: " + name);
        return material;
    }

    /** 다른 항목의 이름. 적지 않았으면 null. */
    static String reference(ConfigurationSection section, String key, String what, DefinitionStore<?> store) {
        String id = section.getString(key, "");
        if (id.isEmpty()) return null;
        if (!store.exists(id)) throw new IllegalArgumentException("없는 " + what + "입니다: " + id);
        return id;
    }

    static String required(ConfigurationSection section, String key, String what, DefinitionStore<?> store) {
        String id = reference(section, key, what, store);
        if (id == null) throw new IllegalArgumentException(what + "을(를) 골라 주세요 (" + key + ")");
        return id;
    }

    /** 적지 않았거나 비어 있으면 늘 만족하는 조건. */
    static ConditionSet conditions(RpgCoreApi core, List<?> raw) {
        return raw == null || raw.isEmpty() ? new ConditionSet(List.of()) : core.parseConditions(raw);
    }

    static RewardSet rewards(RpgCoreApi core, List<?> raw) {
        return raw == null || raw.isEmpty() ? new RewardSet(List.of()) : core.parseRewards(raw);
    }

    static boolean isIn(Location location, String world) {
        return location.getWorld() != null && location.getWorld().getName().equals(world);
    }
}
