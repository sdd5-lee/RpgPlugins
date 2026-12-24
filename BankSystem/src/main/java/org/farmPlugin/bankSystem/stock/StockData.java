package org.farmPlugin.bankSystem.stock;

import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class StockData {
    private static final int HISTORY_SIZE = 5;

    private final String name;
    private final ItemStack icon;
    private final int slot;
    private long currentPrice;
    private long previousPrice;
    private long minPrice;
    private long maxPrice;
    private double volatility;

    // 💡 레버리지 및 초기화 시스템을 위한 신규 변수
    private final long initialPrice;
    private final boolean isLeverage;
    private int consecutiveDrops = 0;

    private final List<Long> priceHistory = new ArrayList<>();

    public StockData(String name, ItemStack icon, int slot, long currentPrice, long previousPrice, long minPrice, long maxPrice, double volatility, long initialPrice, boolean isLeverage) {
        this.name = name;
        this.icon = icon;
        this.slot = slot;
        this.currentPrice = currentPrice;
        this.previousPrice = previousPrice;
        this.minPrice = minPrice;
        this.maxPrice = maxPrice;
        this.volatility = volatility;
        this.initialPrice = initialPrice;
        this.isLeverage = isLeverage;
    }

    public String getName() { return name; }
    public ItemStack getIcon() { return icon; }
    public int getSlot() { return slot; }
    public long getCurrentPrice() { return currentPrice; }
    public long getPreviousPrice() { return previousPrice; }
    public long getMinPrice() { return minPrice; }
    public long getMaxPrice() { return maxPrice; }
    public double getVolatility() { return volatility; }

    public long getInitialPrice() { return initialPrice; }
    public boolean isLeverage() { return isLeverage; }
    public int getConsecutiveDrops() { return consecutiveDrops; }

    public void setVolatility(double volatility) { this.volatility = volatility; }
    public void setConsecutiveDrops(int drops) { this.consecutiveDrops = drops; }

    /** 가격 상·하한을 변경합니다. 현재가가 새 범위를 벗어나면 즉시 범위 안으로 맞춥니다. */
    public void setLimits(long minPrice, long maxPrice) {
        this.minPrice = minPrice;
        this.maxPrice = maxPrice;
        this.currentPrice = Math.max(minPrice, Math.min(maxPrice, this.currentPrice));
    }

    public void updatePrice(long newPrice) {
        // 💡 하락 스택 누적 로직
        if (newPrice < this.currentPrice) {
            this.consecutiveDrops++;
        } else {
            this.consecutiveDrops = 0;
        }

        this.previousPrice = this.currentPrice;
        this.currentPrice = Math.max(minPrice, Math.min(maxPrice, newPrice));

        priceHistory.add(0, this.currentPrice);
        while (priceHistory.size() > HISTORY_SIZE) {
            priceHistory.remove(priceHistory.size() - 1);
        }
    }

    // 💡 강제 초기화 시 발동되는 리셋 메서드
    public void resetToInitial() {
        this.previousPrice = this.currentPrice;
        this.currentPrice = this.initialPrice;
        this.consecutiveDrops = 0;

        priceHistory.add(0, this.currentPrice);
        while (priceHistory.size() > HISTORY_SIZE) {
            priceHistory.remove(priceHistory.size() - 1);
        }
    }

    public List<Long> getPriceHistory() {
        return Collections.unmodifiableList(priceHistory);
    }

    public void loadPriceHistory(List<Long> history) {
        priceHistory.clear();
        if (history != null) {
            priceHistory.addAll(history);
            while (priceHistory.size() > HISTORY_SIZE) {
                priceHistory.remove(priceHistory.size() - 1);
            }
        }
    }
}