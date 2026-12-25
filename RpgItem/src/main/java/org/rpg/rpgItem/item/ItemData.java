package org.rpg.rpgItem.item;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 장비 하나에 저장된 값. 수치가 아니라 이름과 무작위 비율만 저장해서, 설정을 바꾸면 이미 있는 장비에도 적용된다.
 *
 * @param options 옵션 이름과 무작위 비율(0~1)
 * @param runes   들어 있는 룬의 이름
 */
public record ItemData(Map<String, Double> options, List<String> runes) {

    static ItemData parse(String options, String runes) {
        Map<String, Double> parsed = new LinkedHashMap<>();
        for (String entry : split(options)) {
            int colon = entry.lastIndexOf(':');
            if (colon < 1) continue;
            try {
                parsed.put(entry.substring(0, colon), Math.clamp(Double.parseDouble(entry.substring(colon + 1)), 0, 1));
            } catch (NumberFormatException ignored) {
                // 읽을 수 없는 옵션은 없는 것으로 본다
            }
        }
        return new ItemData(parsed, new ArrayList<>(split(runes)));
    }

    private static List<String> split(String text) {
        return text == null || text.isEmpty() ? List.of() : List.of(text.split(","));
    }

    String optionText() {
        return options.entrySet().stream().map(entry -> entry.getKey() + ":" + entry.getValue()).collect(Collectors.joining(","));
    }

    String runeText() {
        return String.join(",", runes);
    }
}
