package org.rpg.rpgQuest.content;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.Sections;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** 도감을 정한 만큼 채우면 한 번 받는 보상. */
public record Stage(int percent, RewardSet rewards, List<String> rewardTexts) {

    static List<Stage> readAll(ConfigurationSection parent, String key, RpgCoreApi core, Function<List<?>, List<String>> describe) {
        List<Stage> result = new ArrayList<>();
        for (Map<?, ?> raw : parent.getMapList(key)) {
            ConfigurationSection section = Sections.fromMap(raw);
            int percent = Yaml.whole(section, "percent", 0, 1, 100);
            if (percent == 0) throw new IllegalArgumentException(key + "에는 percent가 필요합니다");
            if (result.stream().anyMatch(stage -> stage.percent == percent)) throw new IllegalArgumentException("같은 percent가 두 번 있습니다: " + percent);
            List<?> rewards = section.getList("rewards");
            result.add(new Stage(percent, Yaml.rewards(core, rewards), describe.apply(rewards)));
        }
        result.sort((a, b) -> Integer.compare(a.percent, b.percent));
        return List.copyOf(result);
    }

    public boolean isReached(int opened, int total) {
        return total > 0 && opened * 100L >= (long) percent * total;
    }
}
