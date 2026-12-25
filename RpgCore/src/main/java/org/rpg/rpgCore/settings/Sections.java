package org.rpg.rpgCore.settings;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 설정 값의 모양을 바꾸는 도구. */
public final class Sections {

    private Sections() {
    }

    /** 원본을 바꾸지 않고 고칠 수 있는 복사본. null이면 비어 있는 것을 준다. */
    public static ConfigurationSection copy(ConfigurationSection source) {
        ConfigurationSection copy = new MemoryConfiguration();
        if (source != null) toMap(source).forEach((key, value) -> put(copy, key, value));
        return copy;
    }

    /** 그 자리의 내용을 통째로 바꾼다. 바뀐 값만 다시 적어서, 파일에 적힌 설명을 남긴다. */
    public static void replace(ConfigurationSection parent, String path, ConfigurationSection next) {
        if (next == null) {
            parent.set(path, null);
            return;
        }
        ConfigurationSection target = parent.getConfigurationSection(path);
        if (target == null) target = parent.createSection(path);
        for (String key : target.getKeys(false)) if (!next.contains(key)) target.set(key, null);
        for (String key : next.getKeys(false)) {
            if (next.isConfigurationSection(key)) replace(target, key, next.getConfigurationSection(key));
            else if (!next.get(key).equals(target.get(key))) target.set(key, next.get(key));
        }
    }

    /** 목록에 든 {@code {이름: 값}}을 읽기 쉬운 모양으로 바꾼다. */
    public static ConfigurationSection fromMap(Map<?, ?> map) {
        ConfigurationSection section = new MemoryConfiguration();
        map.forEach((key, value) -> put(section, String.valueOf(key), value));
        return section;
    }

    private static void put(ConfigurationSection section, String key, Object value) {
        if (value instanceof Map<?, ?> nested) {
            ConfigurationSection child = section.createSection(key);
            nested.forEach((childKey, childValue) -> put(child, String.valueOf(childKey), childValue));
        } else {
            section.set(key, value);
        }
    }

    /** {@link #fromMap}의 반대. */
    public static Map<String, Object> toMap(ConfigurationSection section) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            Object value = section.get(key);
            result.put(key, value instanceof ConfigurationSection nested ? toMap(nested) : value);
        }
        return result;
    }

    /** 목록을 복사한다. 적혀 있지 않으면 비어 있다. */
    public static List<Object> list(ConfigurationSection section, String path) {
        List<?> list = section.getList(path);
        return list == null ? new ArrayList<>() : new ArrayList<>(list);
    }

    /** 정수면 정수로 저장해서 파일을 읽기 쉽게 한다. */
    public static Number compact(double value) {
        if (value == Math.rint(value) && Math.abs(value) <= Integer.MAX_VALUE) return (int) value;
        return value;
    }

    /** 소수점 아래의 0을 뺀 글자. */
    public static String number(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e15) return String.valueOf((long) value);
        return String.valueOf(value);
    }
}
