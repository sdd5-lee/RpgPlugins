package org.rpg.rpgCore.hook;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.Reward;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.core.BuiltIns;
import org.rpg.rpgStat.api.RpgStatApi;

/** RpgStat이 있을 때만 불러온다. */
public final class StatHook {

    private StatHook() {
    }

    public static void register(RpgCoreApi core) {
        core.registerCondition("level", entry -> {
            if (!entry.has("min") && !entry.has("max")) throw new IllegalArgumentException("min이나 max가 필요합니다");
            int min = entry.has("min") ? entry.amount("min", 1) : 1;
            int max = entry.has("max") ? entry.amount("max", min) : Integer.MAX_VALUE;
            String range = max == Integer.MAX_VALUE ? min + " 이상" : entry.has("min") ? min + "~" + max : max + " 이하";
            return BuiltIns.condition(player -> stats().getLevel(player) >= min && stats().getLevel(player) <= max,
                    player -> "레벨 " + range + " (지금 " + stats().getLevel(player) + ")");
        });
        core.registerReward("stat-points", entry -> {
            int amount = entry.amount("amount", 1);
            return new Reward() {
                @Override
                public void give(Player player, Context context) {
                    if (!stats().grantPoints(player, context.source(), amount)) {
                        throw new IllegalStateException("RpgStat에 이미 받은 기록이 있어 스탯 포인트를 주지 않았습니다");
                    }
                }

                @Override
                public boolean needsSource() {
                    return true;
                }
            };
        });
    }

    private static RpgStatApi stats() {
        RpgStatApi api = Bukkit.getServicesManager().load(RpgStatApi.class);
        if (api == null) throw new IllegalStateException("RpgStat이 꺼져 있습니다");
        return api;
    }
}
