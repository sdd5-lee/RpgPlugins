package org.rpg.rpgMob.content;

import org.bukkit.configuration.ConfigurationSection;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** 레벨마다 다음 레벨까지 필요한 경험치. */
public final class ExpTable {

    private final Map<Integer, Long> needed;

    private ExpTable(Map<Integer, Long> needed) {
        this.needed = needed;
    }

    /** 1레벨부터 이어지는 곳까지만 읽고, 빠지거나 잘못된 레벨은 {@code problems}에 알린다. */
    public static ExpTable read(ConfigurationSection config, Consumer<String> problems) {
        Map<Integer, Long> needed = new HashMap<>();
        for (String key : config.getKeys(false)) {
            if (!key.matches("[1-9][0-9]{0,8}")) problems.accept("레벨은 숫자로 적습니다: " + key);
            else if (!(config.get(key) instanceof Number number) || number.longValue() < 1) problems.accept(key + "레벨에는 1 이상의 숫자가 필요합니다: " + config.get(key));
            else needed.put(Integer.parseInt(key), number.longValue());
        }
        int last = 0;
        while (needed.containsKey(last + 1)) last++;
        int end = last;
        if (needed.size() > last) problems.accept((last + 1) + "레벨이 없어서 그 뒤의 레벨은 쓰지 않습니다");
        else if (last == 0) problems.accept("비어 있어서 레벨이 오르지 않습니다");
        needed.keySet().removeIf(level -> level > end);
        return new ExpTable(needed);
    }

    /** 시작값: 같은 레벨 몬스터의 경험치에 잡아야 할 마리 수를 곱한 것. */
    public static int suggested(int level) {
        return (10 + 3 * (level - 1)) * (8 + 4 * (level - 1));
    }

    /** 더 오를 수 없는 레벨이면 0. */
    public long needed(int level) {
        return needed.getOrDefault(level, 0L);
    }
}
