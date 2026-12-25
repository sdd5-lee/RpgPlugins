package org.Economy.economyShop;

import org.Economy.economyShop.command.ShopCommand;
import org.Economy.economyShop.shop.ShopListener;
import org.Economy.economyShop.shop.ShopManager;
import org.Economy.economyShop.shop.ShopSettingsListener;
import org.Economy.economyShop.shop.ShopSettingsManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.function.Consumer;

public class EconomyShopPlugin extends JavaPlugin {

    private static EconomyShopPlugin instance;
    private ShopManager shopManager;
    private ShopSettingsManager shopSettingsManager;

    /** RpgCore가 없으면 null. */
    private Consumer<Player> shopList;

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

        // RpgCore 클래스를 쓰므로 플러그인이 있을 때만 불러온다
        if (Bukkit.getPluginManager().isPluginEnabled("RpgCore")) {
            shopList = SettingsHook.register(this, shopManager, shopSettingsManager);
            // 아이템을 만드는 플러그인이 모두 켜진 뒤에 찾는다
            Bukkit.getScheduler().runTask(this, () -> shopManager.useNamedItems(new RpgItems()));
        }

        // ==========================================
        // 🚀 자동 저장 타이머 (5분 = 6000틱 마다 실행, 안전망 - 거래는 1초 안에 저장됨)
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

    /** 상점을 만들고 고치는 창을 연다. 창을 쓸 수 없으면 false. */
    public boolean openShopList(Player player) {
        if (shopList == null) return false;
        shopList.accept(player);
        return true;
    }

    public ShopManager getShopManager() { return shopManager; }
    public ShopSettingsManager getShopSettingsManager() { return shopSettingsManager; }
}