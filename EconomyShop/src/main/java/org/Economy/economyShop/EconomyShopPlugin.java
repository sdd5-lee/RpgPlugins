package org.Economy.economyShop;

import org.Economy.economyShop.command.ShopCommand;
import org.Economy.economyShop.shop.ShopListener;
import org.Economy.economyShop.shop.ShopManager;
import org.Economy.economyShop.shop.ShopSettingsListener;
import org.Economy.economyShop.shop.ShopSettingsManager;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public class EconomyShopPlugin extends JavaPlugin {

    private static EconomyShopPlugin instance;
    private ShopManager shopManager;
    private ShopSettingsManager shopSettingsManager;

    @Override
    public void onEnable() {
        instance = this;

        shopManager = new ShopManager(this);
        shopSettingsManager = new ShopSettingsManager(this);

        ShopCommand shopCommand = new ShopCommand(this);
        getCommand("상점").setExecutor(shopCommand);
        getCommand("상점").setTabCompleter(shopCommand);

        Bukkit.getPluginManager().registerEvents(new ShopListener(this), this);
        Bukkit.getPluginManager().registerEvents(new ShopSettingsListener(this), this);

        // ==========================================
        // 🚀 자동 저장 타이머 (5분 = 6000틱 마다 실행, 안전망 - 거래는 이미 즉시 저장됨)
        // ==========================================
        getServer().getScheduler().runTaskTimer(this, () -> {
            if (shopManager != null) {
                shopManager.saveConfig();
                getLogger().info("[자동저장] 상점 데이터를 안전하게 저장했습니다.");
            }
        }, 6000L, 6000L);

        getLogger().info("EconomyShop 모듈이 활성화되었습니다.");
    }

    @Override
    public void onDisable() {
        getLogger().info("EconomyShop 모듈 종료 중... 데이터를 저장합니다.");

        // ★ 서버 종료 시 데이터 증발을 막기 위한 최종 저장
        if (shopManager != null) {
            shopManager.saveConfig();
        }

        getServer().getScheduler().cancelTasks(this);
    }

    public static EconomyShopPlugin getInstance() { return instance; }
    public ShopManager getShopManager() { return shopManager; }
    public ShopSettingsManager getShopSettingsManager() { return shopSettingsManager; }
}