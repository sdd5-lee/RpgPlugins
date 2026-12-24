package org.Economy.economyCorePlugin;

import org.Economy.economyCorePlugin.Tab.EconomyExpansion;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class EconomyCorePlugin extends JavaPlugin {
    public static EconomyCorePlugin instance;
    private EconomyManager economyManager;
    private long eventEndTime = 0;
    @Override
    public void onEnable() {
        instance = this;
        getLogger().info("EconomyCore 시스템 부팅 중...");

        economyManager = new EconomyManager();

        // (기존 PAPI 등록 코드)
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new EconomyExpansion(this).register();
            getLogger().info("PlaceholderAPI 연동 성공! (%mycore_...% 사용 가능)");
        } else {
            getLogger().warning("PlaceholderAPI를 찾을 수 없어 연동하지 못했습니다.");
        }

        // ==========================================
        // ★ 명령어 등록 코드 추가 ★
        // ==========================================
        if (getCommand("코어") != null) {
            getCommand("코어").setExecutor(new CoreCommand());
            getCommand("코어").setTabCompleter(new CoreCommand());
        }

        getLogger().info("시스템 부팅 완료!");
    }
    @Override
    public void onDisable() {
        getLogger().info("EconomyCore 시스템 종료 중...");
        getServer().getScheduler().cancelTasks(this);
    }
    public static EconomyCorePlugin getInstance() {
        return instance;
    }

    public EconomyManager getEconomyManager() {
        return economyManager;
    }
    public void startEventTimer(int seconds) {
        // 현재 시간 + (원하는 초 * 1000밀리초) = 종료될 시간
        this.eventEndTime = System.currentTimeMillis() + (seconds * 1000L);
    }

    // 타이머 강제 종료 메서드
    public void stopEventTimer() {
        this.eventEndTime = 0;
    }

    // 종료 시간 반환
    public long getEventEndTime() {
        return this.eventEndTime;
    }
}
