package org.farmPlugin.bankSystem;

import org.Economy.economyCorePlugin.EconomyCorePlugin;
import org.Economy.economyCorePlugin.IEconomyProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Objects;
import java.util.UUID;

public final class BankSystem extends JavaPlugin {
    private static BankSystem instance;
    private BankManager bankManager;

    @Override
    public void onEnable() {
        instance = this;

        bankManager = new BankManager();
        bankManager.loadBank(this);

        // ==========================================
        // ★ 코어 플러그인에 의존성 주입 (관계 역전) ★
        // ==========================================
        if (getServer().getPluginManager().getPlugin("EconomyCorePlugin") != null) {
            EconomyCorePlugin.getInstance().getEconomyManager().setProvider(new IEconomyProvider() {
                @Override
                public long getBalance(UUID uuid) {
                    return bankManager.getMoney(uuid);
                }

                @Override
                public void deposit(UUID uuid, long amount) {
                    bankManager.addMoney(uuid, amount);
                }

                @Override
                public boolean withdraw(UUID uuid, long amount) {
                    if (bankManager.getMoney(uuid) >= amount) {
                        bankManager.withdraw(uuid, amount);
                        return true;
                    }
                    return false;
                }
            });

            getLogger().info("EconomyCorePlugin 연동을 완료했습니다.");
        }

        // 3. 명령어 및 리스너 등록
        Objects.requireNonNull(this.getCommand("돈")).setExecutor(new BankCommand(bankManager));
        getServer().getPluginManager().registerEvents(new ChequeListener(bankManager), this);

        // RpgCore 클래스를 쓰므로 플러그인이 있을 때만 불러온다
        if (getServer().getPluginManager().isPluginEnabled("RpgCore")) SettingsHook.register(this, bankManager.getChequeSettings());

        getServer().getScheduler().runTaskTimer(this, bankManager::saveBank, 6000L, 6000L);

        // 잔액이 바뀌었으면 5초 안에 저장해서 서버가 갑자기 꺼져도 손실을 줄인다.
        getServer().getScheduler().runTaskTimer(this, bankManager::saveIfDirty, 100L, 100L);

        getLogger().info("경제 시스템 부팅 완료! (메모리 캐싱 및 비동기 저장 활성화)");
    }

    @Override
    public void onDisable() {
        getLogger().info("경제 시스템 종료 중... 메모리 데이터를 안전하게 디스크에 저장합니다.");
        if (bankManager != null){
            bankManager.saveBank();
        }
        getServer().getScheduler().cancelTasks(this);
    }

    public static BankSystem getInstance() { return instance; }
    public BankManager getBankManager() { return bankManager; }
}