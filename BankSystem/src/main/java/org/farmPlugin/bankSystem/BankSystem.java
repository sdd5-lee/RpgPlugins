package org.farmPlugin.bankSystem;

import org.Economy.economyCorePlugin.EconomyCorePlugin;
import org.Economy.economyCorePlugin.IEconomyProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.bankSystem.stock.StockCommand;
import org.farmPlugin.bankSystem.stock.StockGUIListener;
import org.farmPlugin.bankSystem.stock.StockManager;

import java.util.Objects;
import java.util.UUID;

public final class BankSystem extends JavaPlugin {
    private static BankSystem instance;
    private BankManager bankManager;
    private StockManager stockManager; // 주식 매니저 선언

    @Override
    public void onEnable() {
        instance = this;

        AttackSettings.load(this); // 공격권 대상제외/운영자제외 설정 파일에서 불러오기

        bankManager = new BankManager();
        bankManager.loadBank(this);
        stockManager = new StockManager(this, bankManager);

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
        AttackGuiManager attackGuiManager = new AttackGuiManager(bankManager);
        Objects.requireNonNull(this.getCommand("돈")).setExecutor(new BankCommand(bankManager, attackGuiManager));
        getServer().getPluginManager().registerEvents(new ChequeListener(bankManager), this);
        getServer().getPluginManager().registerEvents(new StockGUIListener(stockManager), this);
        Objects.requireNonNull(this.getCommand("주식")).setExecutor(new StockCommand(stockManager));
        getServer().getPluginManager().registerEvents(new AttackTicketListener(bankManager), this);
        getServer().getPluginManager().registerEvents(attackGuiManager, this);

        getServer().getScheduler().runTaskTimer(this, () -> {
            bankManager.saveBank();
            stockManager.saveStocks();
        }, 6000L, 6000L);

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
        if (stockManager != null){
            stockManager.shutdown();
        }
    }

    public static BankSystem getInstance() { return instance; }
    public BankManager getBankManager() { return bankManager; }
    public StockManager getStockManager() { return stockManager; }
}