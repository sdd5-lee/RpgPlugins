package org.rpg.rpgMob.content;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.Set;
import java.util.ArrayList;

/**
 * 드롭 한 줄.
 *
 * @param items  RpgCore 형식의 아이템 이름. 여러 개면 떨어질 때마다 하나를 고른다
 * @param chance 0부터 100까지의 확률
 */
public record Drop(List<String> items, double chance, int min, int max, Luck luck) {

    /** 행운을 적용하는 방법. */
    public enum Luck {
        AMOUNT("amount", "개수"),
        CHANCE("chance", "확률"),
        NONE("none", "적용 안 함");

        private final String id;
        private final String displayName;

        Luck(String id, String displayName) {
            this.id = id;
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
        }

        public Luck next() {
            return values()[(ordinal() + 1) % values().length];
        }

        private static Luck find(String text) {
            for (Luck luck : values()) {
                if (luck.id.equalsIgnoreCase(text)) return luck;
            }
            throw new IllegalArgumentException("luck에는 amount, chance, none 중 하나를 씁니다: " + text);
        }
    }

    private static final Set<String> KEYS = Set.of("item", "items", "chance", "amount", "luck");

    public Drop {
        items = List.copyOf(items);
        if (items.isEmpty()) throw new IllegalArgumentException("드롭에 아이템이 없습니다");
        if (!(chance >= 0 && chance <= 100)) throw new IllegalArgumentException("chance는 0부터 100까지입니다: " + chance);
        if (min < 1 || max < min) throw new IllegalArgumentException("amount가 잘못되었습니다: " + min + "~" + max);
    }

    public Drop withChance(double next) {
        // 0.1씩 더하고 빼도 0.30000000000000004처럼 저장되지 않게 한다
        return new Drop(items, Math.clamp(Math.round(next * 1000) / 1000.0, 0, 100), min, max, luck);
    }

    public Drop withLuck(Luck next) {
        return new Drop(items, chance, min, max, next);
    }

    // ==========================================
    // 설정 파일
    // ==========================================

    /** @throws IllegalArgumentException 한 줄이라도 잘못되면 */
    public static List<Drop> parseAll(List<?> raw) {
        List<Drop> drops = new ArrayList<>();
        if (raw == null) return drops;
        for (Object line : raw) {
            if (!(line instanceof Map<?, ?> map)) throw new IllegalArgumentException("drops의 형식이 잘못되었습니다: " + line);
            drops.add(parse(map));
        }
        return drops;
    }

    /** @throws IllegalArgumentException 잘못된 값이 있으면 */
    public static Drop parse(Map<?, ?> map) {
        Set<String> unknown = new TreeSet<>();
        map.keySet().forEach(key -> unknown.add(String.valueOf(key)));
        unknown.removeAll(KEYS);
        if (!unknown.isEmpty()) throw new IllegalArgumentException("알 수 없는 항목입니다: " + String.join(", ", unknown));
        if (map.containsKey("item") == map.containsKey("items")) throw new IllegalArgumentException("item이나 items 중 하나만 적어야 합니다");
        List<String> items = map.get("items") instanceof List<?> list ? list.stream().map(String::valueOf).toList()
                : List.of(String.valueOf(map.containsKey("item") ? map.get("item") : map.get("items")));
        if (!(map.get("chance") instanceof Number chance)) throw new IllegalArgumentException("chance에는 숫자가 필요합니다");
        String[] amount = String.valueOf(map.containsKey("amount") ? map.get("amount") : 1).split("~", 2);
        try {
            int min = Integer.parseInt(amount[0].trim());
            int max = Integer.parseInt(amount[amount.length - 1].trim());
            Luck luck = map.containsKey("luck") ? Luck.find(String.valueOf(map.get("luck"))) : Luck.AMOUNT;
            return new Drop(items, chance.doubleValue(), min, max, luck);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("amount에는 1이나 1~2 같은 값이 필요합니다: " + map.get("amount"));
        }
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        if (items.size() == 1) map.put("item", items.getFirst());
        else map.put("items", items);
        map.put("chance", chance);
        map.put("amount", min == max ? min : min + "~" + max);
        map.put("luck", luck.id);
        return map;
    }
}
