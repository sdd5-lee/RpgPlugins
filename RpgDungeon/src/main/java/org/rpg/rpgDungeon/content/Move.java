package org.rpg.rpgDungeon.content;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;

/**
 * 동작 몇 개를 이은 공격이나 스킬.
 *
 * @param name   맞은 사람에게 보여 줄 이름
 * @param look   이펙트의 이름
 * @param embers 파티가 끈 불씨가 이만큼이면 쓰지 않는다. 0이면 늘 쓴다
 */
public record Move(String name, String look, int embers, List<Step> steps) {

    static Move read(ConfigurationSection section) {
        List<Step> steps = Yaml.list(section, "steps", Step::read);
        if (steps.isEmpty()) throw new IllegalArgumentException("동작이 없는 패턴이 있습니다: " + section.getString("name", "이름 없음"));
        return new Move(Yaml.text(section, "name"), Yaml.look(section), Yaml.whole(section, "embers", 0, 0, 100), steps);
    }
}
