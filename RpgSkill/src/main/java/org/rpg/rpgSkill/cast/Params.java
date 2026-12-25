package org.rpg.rpgSkill.cast;

import java.util.function.UnaryOperator;

/** MythicMobs 스킬 줄에 적힌 값. 숫자 자리에는 숫자나 스킬의 values 이름을 쓸 수 있다. */
public final class Params {

    private final SkillCast cast;
    private final UnaryOperator<String> source;

    /** @param source 이름으로 값을 찾는다. 적지 않은 값이면 null */
    public Params(SkillCast cast, UnaryOperator<String> source) {
        this.cast = cast;
        this.source = source;
    }

    public String text(String key, String fallback) {
        String value = source.apply(key);
        return value == null || value.isBlank() ? fallback : value;
    }

    public boolean has(String key) {
        return text(key, null) != null;
    }

    public double number(String key, double fallback) {
        String value = text(key, null);
        if (value == null) return fallback;
        try {
            return cast.value(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + "에 적은 " + value + "은(는) 숫자도, values에 있는 이름도 아닙니다");
        }
    }

    public int integer(String key, int fallback) {
        return (int) Math.round(number(key, fallback));
    }

    /** 초로 적은 시간을 틱으로 바꾼다. */
    public int ticks(String key, double fallbackSeconds) {
        return (int) Math.round(number(key, fallbackSeconds) * 20);
    }

    public boolean flag(String key, boolean fallback) {
        return Boolean.parseBoolean(text(key, String.valueOf(fallback)));
    }

    /** 스킬이 거는 RpgStat 효과의 단계. */
    public int tier(String nameOrNumber) {
        return Math.clamp(Math.round(cast.value(nameOrNumber)), 1, 3);
    }
}
