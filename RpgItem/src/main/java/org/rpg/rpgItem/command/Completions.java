package org.rpg.rpgItem.command;

import java.util.Collection;
import java.util.List;

final class Completions {

    private Completions() {
    }

    static List<String> match(String typed, Collection<String> candidates) {
        return candidates.stream().filter(text -> text.startsWith(typed)).toList();
    }

    /** 숫자가 아니거나 범위를 벗어나면 IllegalArgumentException. */
    static long number(String text, long min, long max) {
        long value;
        try {
            value = Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("숫자가 아닙니다: " + text);
        }
        if (value < min || value > max) throw new IllegalArgumentException(min + "부터 " + max + "까지 쓸 수 있습니다: " + text);
        return value;
    }
}
