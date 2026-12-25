package org.rpg.rpgQuest.content;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgQuest.api.Ending;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * config.yml.
 *
 * @param lineTicks   대사 한 줄이 나온 뒤 다음 줄까지의 시간
 * @param range       대화를 시작한 곳에서 이보다 멀어지면 대화가 끊긴다
 * @param codexText   새 도감 항목의 이야기를 채팅에 보일지
 * @param emberRewards 불씨 하나를 처음 껐을 때
 * @param codexStages 모든 도감을 합쳐서 센 보상
 */
public record Settings(int lineTicks, double range, boolean codexText, RewardSet emberRewards, List<String> emberRewardTexts,
                       List<Stage> codexStages, Map<Ending, EndingText> endings) {

    public record EndingText(String title, List<String> lines, RewardSet rewards) {
    }

    static Settings read(ConfigurationSection config, RpgCoreApi core, Function<List<?>, List<String>> describe) {
        double range = config.getDouble("dialog.range", 8);
        if (!(range > 0)) throw new IllegalArgumentException("dialog.range는 0보다 커야 합니다");
        Map<Ending, EndingText> endings = new EnumMap<>(Ending.class);
        for (Ending ending : Ending.values()) {
            String path = "endings." + ending.id();
            RewardSet rewards = Yaml.rewards(core, config.getList(path + ".rewards"));
            endings.put(ending, new EndingText(Yaml.color(config.getString(path + ".title", "")), Yaml.lines(config, path + ".lines"), rewards));
        }
        List<?> ember = config.getList("ember-rewards");
        return new Settings(Yaml.whole(config, "dialog.line-ticks", 50, 1, 1200), range, config.getBoolean("codex.show-text", true),
                Yaml.rewards(core, ember), describe.apply(ember), Stage.readAll(config, "codex.all-stages", core, describe), Map.copyOf(endings));
    }
}
