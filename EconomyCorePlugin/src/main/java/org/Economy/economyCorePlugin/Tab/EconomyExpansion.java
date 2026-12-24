package org.Economy.economyCorePlugin.Tab;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.Economy.economyCorePlugin.EconomyCorePlugin;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

public class EconomyExpansion extends PlaceholderExpansion {

    private final EconomyCorePlugin plugin;

    public EconomyExpansion(EconomyCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getIdentifier() { return "mycore"; }
    @Override
    public String getAuthor() { return "YourName"; }
    @Override
    public String getVersion() { return "1.0.0"; }
    @Override
    public boolean persist() { return true; }

    private String formatMoneyShort(long amount) {
        if (amount >= 1_000_000_000_000L) return String.format("%.1f조", amount / 1_000_000_000_000.0).replace(".0조", "조");
        else if (amount >= 100_000_000L) return String.format("%.1f억", amount / 100_000_000.0).replace(".0억", "억");
        else if (amount >= 10_000L) return String.format("%.1f만", amount / 10_000.0).replace(".0만", "만");
        return String.format("%,d", amount);
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (player == null || !player.isOnline()) return "";
        Player p = player.getPlayer();

        // 1. 돈 데이터 (의존성 역전된 Provider를 통해 값을 가져옴)
        if (params.equalsIgnoreCase("money")) {
            long balance = plugin.getEconomyManager().getBalance(p.getUniqueId());
            return formatMoneyShort(balance);
        }

        // 2. 타이머 (코어 고유 기능)
        if (params.equalsIgnoreCase("time")) {
            long endTime = plugin.getEventEndTime();
            long currentTime = System.currentTimeMillis();

            if (endTime == 0 || currentTime >= endTime) return "00:00";

            long timeLeft = (endTime - currentTime) / 1000;
            return String.format("%02d:%02d", timeLeft / 60, timeLeft % 60);
        }

        return null; // 팀과 직업 코드는 완전히 삭제!
    }
}