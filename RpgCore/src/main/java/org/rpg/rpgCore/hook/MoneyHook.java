package org.rpg.rpgCore.hook;

import org.Economy.economyCorePlugin.EconomyCorePlugin;
import org.Economy.economyCorePlugin.EconomyManager;
import org.bukkit.Material;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.core.BuiltIns;
import org.rpg.rpgCore.settings.EntryType;
import org.rpg.rpgCore.settings.Fields;

/** EconomyCorePlugin이 있을 때만 불러온다. */
public final class MoneyHook {

    private MoneyHook() {
    }

    public static void register(RpgCoreApi core) {
        core.registerCondition(EntryType.of("money", "돈을 가지고 있음", Material.GOLD_INGOT, Fields.integer("min", "최소", 1000, 1, Integer.MAX_VALUE)), entry -> {
            long min = entry.integer("min", 1);
            return BuiltIns.condition(player -> economy().getBalance(player.getUniqueId()) >= min,
                    player -> "돈 " + min + " (지금 " + economy().getBalance(player.getUniqueId()) + ")");
        });
        core.registerReward(EntryType.of("money", "돈", Material.GOLD_INGOT, Fields.integer("amount", "금액", 1000, 1, Integer.MAX_VALUE)), entry -> {
            long amount = entry.integer("amount", 1);
            return (player, context) -> {
                long before = economy().getBalance(player.getUniqueId());
                economy().deposit(player.getUniqueId(), amount);
                // 은행 플러그인이 없으면 아무 일도 하지 않고 끝나므로 직접 확인한다
                if (economy().getBalance(player.getUniqueId()) - before != amount) throw new IllegalStateException("돈 " + amount + "이(가) 들어가지 않았습니다");
                player.sendMessage("§a[보상] §f돈 " + amount + "을(를) 받았습니다.");
            };
        });
    }

    private static EconomyManager economy() {
        return EconomyCorePlugin.getInstance().getEconomyManager();
    }
}
