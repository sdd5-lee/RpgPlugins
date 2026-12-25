package org.rpg.rpgMob.effect;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.block.data.BlockData;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/** 이펙트 부품에 적은 값. 예: {@code {color=7CFF5A;time=10}}. 잘못된 값이면 IllegalArgumentException. */
record Options(Function<String, String> source) {

    String text(String key, String fallback) {
        String text = source.apply(key);
        return text == null || text.isBlank() ? fallback : text.trim();
    }

    boolean has(String key) {
        return text(key, null) != null;
    }

    double number(String key, double fallback, double min, double max) {
        String text = text(key, null);
        if (text == null) return fallback;
        double value;
        try {
            value = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + "에는 숫자를 씁니다: " + text);
        }
        if (!(value >= min && value <= max)) throw new IllegalArgumentException(key + "은(는) " + min + "부터 " + max + "까지 쓸 수 있습니다: " + text);
        return value;
    }

    int whole(String key, int fallback, int min, int max) {
        return (int) Math.round(number(key, fallback, min, max));
    }

    boolean isTrue(String key) {
        return Boolean.parseBoolean(text(key, "false"));
    }

    Color color(String key, String fallback) {
        String text = text(key, fallback);
        try {
            return Color.fromRGB(Integer.parseInt(text, 16));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(key + "에는 7CFF5A 같은 여섯 자리 색을 씁니다: " + text);
        }
    }

    /** {@code MUD+PACKED_MUD}처럼 여러 개를 적을 수 있다. */
    List<BlockData> blocks(String key, String fallback) {
        return Arrays.stream(text(key, fallback).split("\\+")).map(name -> {
            Material material = Material.matchMaterial(name);
            if (material == null || !material.isBlock()) throw new IllegalArgumentException("없는 블록입니다: " + name);
            return material.createBlockData();
        }).toList();
    }

    Material item(String key, String fallback) {
        String name = text(key, fallback);
        Material material = Material.matchMaterial(name);
        if (material == null || !material.isItem()) throw new IllegalArgumentException("없는 아이템입니다: " + name);
        return material;
    }

    <E extends Enum<E>> E choice(Class<E> type, String key, E fallback) {
        String text = text(key, null);
        if (text == null) return fallback;
        return Arrays.stream(type.getEnumConstants()).filter(each -> each.name().equalsIgnoreCase(text)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(key + "에 쓸 수 없는 값입니다: " + text));
    }
}
