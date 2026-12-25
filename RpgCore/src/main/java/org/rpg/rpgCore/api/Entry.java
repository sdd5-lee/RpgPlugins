package org.rpg.rpgCore.api;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeSet;
import java.util.Set;

/**
 * 설정 파일에 적힌 조건이나 보상 한 줄. 값이 없거나 형식이 다르면 {@link IllegalArgumentException}을 던진다.
 * 읽지 않은 값이 남으면 오타로 보고 거절한다. 그러지 않으면 {@code mim: 30}처럼 틀린 조건이 그냥 통과된다.
 */
public final class Entry {

    private final Map<String, Object> values = new HashMap<>();
    private final Set<String> unread;

    public Entry(Map<?, ?> raw) {
        raw.forEach((key, value) -> values.put(String.valueOf(key), value));
        unread = new TreeSet<>(values.keySet());
    }

    public boolean has(String key) {
        return values.get(key) != null;
    }

    public String text(String key) {
        Object value = read(key);
        if (value instanceof Map<?, ?> || value instanceof Iterable<?>) throw new IllegalArgumentException(key + "에는 글자가 필요합니다");
        String text = String.valueOf(value);
        if (text.isBlank()) throw new IllegalArgumentException(key + "이(가) 비어 있습니다");
        return text;
    }

    /** 정한 값보다 작으면 거절한다. */
    public long integer(String key, long minimum) {
        if (!(read(key) instanceof Number number) || number.doubleValue() != number.longValue()) {
            throw new IllegalArgumentException(key + "에는 정수가 필요합니다");
        }
        if (number.longValue() < minimum) throw new IllegalArgumentException(key + "은(는) " + minimum + " 이상이어야 합니다");
        return number.longValue();
    }

    /** int 범위를 넘는 값도 거절한다. */
    public int amount(String key, int minimum) {
        long value = integer(key, minimum);
        if (value > Integer.MAX_VALUE) throw new IllegalArgumentException(key + "이(가) 너무 큽니다");
        return (int) value;
    }

    /** 적지 않았으면 false. */
    public boolean flag(String key) {
        if (!has(key)) return false;
        if (!(read(key) instanceof Boolean value)) throw new IllegalArgumentException(key + "에는 true나 false가 필요합니다");
        return value;
    }

    private Object read(String key) {
        Object value = values.get(key);
        if (value == null) throw new IllegalArgumentException(key + "이(가) 없습니다");
        unread.remove(key);
        return value;
    }

    public void requireAllRead() {
        if (!unread.isEmpty()) throw new IllegalArgumentException("알 수 없는 항목입니다: " + String.join(", ", unread));
    }
}
