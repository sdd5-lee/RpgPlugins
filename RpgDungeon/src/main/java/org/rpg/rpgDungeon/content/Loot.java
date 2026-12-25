package org.rpg.rpgDungeon.content;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.api.RpgCoreApi;

import java.util.ArrayList;
import java.util.List;

/**
 * 상자에서 나오는 것 한 줄.
 *
 * @param items  이 중 하나를 고른다
 * @param chance 나올 확률(%)
 * @param luck   행운이 확률을 올리는지
 */
public record Loot(List<String> items, double chance, int min, int max, boolean luck) {

    static Loot read(ConfigurationSection section, RpgCoreApi core) {
        List<String> items = new ArrayList<>(section.getStringList("items"));
        String single = Yaml.optional(section, "item");
        if (single != null) items.add(single);
        if (items.isEmpty()) throw new IllegalArgumentException("상자에 넣을 아이템을 골라 주세요");
        items.forEach(item -> core.createItems(item, 1)); // 없는 아이템이면 여기서 거절한다
        int[] amount = Yaml.range(section, "amount", 1, 1, 1, 10_000);
        return new Loot(List.copyOf(items), Yaml.number(section, "chance", 100, 0, 100), amount[0], amount[1], section.getBoolean("luck"));
    }
}
