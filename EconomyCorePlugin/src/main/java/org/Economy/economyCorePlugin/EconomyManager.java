package org.Economy.economyCorePlugin;

import org.bukkit.entity.Player;
import java.util.UUID;

public class EconomyManager {
    private IEconomyProvider provider;

    public EconomyManager() {
    }

    public void setProvider(IEconomyProvider provider) {
        this.provider = provider;
    }

    public long getBalance(UUID uuid){
        if (provider == null) return 0;
        return provider.getBalance(uuid);
    }

    public void deposit(UUID uuid, long amount){
        if (provider == null) return;
        provider.deposit(uuid, amount);
    }

    public boolean processPayment(Player player, long amount, String reason) {
        if (provider == null) return false;
        UUID uuid = player.getUniqueId();
        long currentBalance = getBalance(uuid);
        if (currentBalance >= amount) {
            provider.withdraw(uuid, amount);
            return true;
        }
        return false;
    }
}