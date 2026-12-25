package org.rpg.rpgDungeon.reward;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgDungeon.content.Content;
import org.rpg.rpgDungeon.run.Passage;

import java.time.LocalDateTime;

/** 보스마다 하루에 보상을 받은 횟수(P9). */
public final class DailyCounts {

    private static final String DAILY = "daily";
    private static final String DAY = "day";
    private static final String COUNT = "count";

    private final RpgCoreApi core;
    private final Content content;

    public DailyCounts(RpgCoreApi core, Content content) {
        this.core = core;
        this.content = content;
    }

    /** 새날은 정한 시각에 시작한다. */
    private String today() {
        return LocalDateTime.now().minusHours(content.settings().rewards().resetHour()).toLocalDate().toString();
    }

    private ConfigurationSection find(Player player, String boss) {
        return core.getData(player, Passage.MODULE).getConfigurationSection(DAILY + "." + boss);
    }

    public int used(Player player, String boss) {
        ConfigurationSection record = find(player, boss);
        return record == null || !today().equals(record.getString(DAY)) ? 0 : record.getInt(COUNT);
    }

    public int limit() {
        return content.settings().rewards().dailyLimit();
    }

    public int left(Player player, String boss) {
        return Math.max(0, limit() - used(player, boss));
    }

    /** 바꾼 뒤에 저장은 부르는 쪽이 한다. */
    void set(Player player, String boss, int count) {
        ConfigurationSection data = core.getData(player, Passage.MODULE);
        String path = DAILY + "." + boss;
        data.set(path, null);
        if (count <= 0) return;
        data.set(path + "." + DAY, today());
        data.set(path + "." + COUNT, count);
    }

    public void reset(Player player, String boss) {
        set(player, boss, 0);
        core.markChanged(player);
    }
}
