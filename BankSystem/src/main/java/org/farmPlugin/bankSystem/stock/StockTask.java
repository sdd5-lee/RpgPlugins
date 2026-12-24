package org.farmPlugin.bankSystem.stock;

import org.bukkit.scheduler.BukkitRunnable;

public class StockTask extends BukkitRunnable {
    private final StockManager stockManager;

    public StockTask(StockManager stockManager) {
        this.stockManager = stockManager;
    }

    @Override
    public void run() {
        stockManager.tickCountdown();
    }
}