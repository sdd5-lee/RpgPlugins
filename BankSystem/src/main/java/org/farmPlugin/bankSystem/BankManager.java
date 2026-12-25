package org.farmPlugin.bankSystem;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

public class BankManager {
    private final HashMap<UUID, Long> accounts = new HashMap<>();

    private File dataFile;
    private YamlConfiguration dataConfig;
    private final ChequeSettings chequeSettings = new ChequeSettings();

    // 비동기 저장이 뒤섞여도 오래된 잔액이 최신 파일을 덮어쓰지 않게 하는 순번
    private final AtomicLong saveSeq = new AtomicLong(0);
    private final Object saveLock = new Object();
    private long writtenSeq = 0; // saveLock 안에서만 접근
    private volatile boolean dirty = false; // 마지막 저장 이후 잔액이 바뀌었는지

    // ==========================================
    // 돈 관리 코어 (오직 메모리 맵만 수정 - yml 접근 일절 없음)
    // ==========================================
    public Long getMoney(UUID uuid){
        return accounts.getOrDefault(uuid, 0L);
    }
    public void addMoney(UUID uuid, Long money){
        setMoney(uuid, getMoney(uuid) + money);
    }
    public void setMoney(UUID uuid, Long money){
        accounts.put(uuid, money);
        dirty = true;
    }
    public void withdraw(UUID uuid, Long money){
        setMoney(uuid, getMoney(uuid) - money);
    }

    // ==========================================
    // 데이터 및 설정 로드, 세이브
    // ==========================================
    public void loadBank(JavaPlugin plugin) {
        plugin.saveDefaultConfig();
        chequeSettings.read(plugin.getConfig(), problem -> plugin.getLogger().warning("config.yml: " + problem)).run();

        dataFile = new File(plugin.getDataFolder(), "bank.yml");
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        if (dataConfig.contains("accounts")){
            for (String uuidStr : dataConfig.getConfigurationSection("accounts").getKeys(false)){
                accounts.put(UUID.fromString(uuidStr), dataConfig.getLong("accounts." + uuidStr));
            }
        }
    }

    public void saveIfDirty() {
        if (dirty) saveBank();
    }

    public void saveBank() {
        dirty = false;
        // 1. 메인 스레드에서 메모리 데이터를 config 객체에 세팅
        for (Map.Entry<UUID, Long> entry : accounts.entrySet()){
            dataConfig.set("accounts." + entry.getKey().toString(), entry.getValue());
        }

        String yamlText = dataConfig.saveToString();

        long seq = saveSeq.incrementAndGet();

        Runnable writeTask = () -> {
            synchronized (saveLock) {
                if (seq <= writtenSeq) return; // 이미 더 최신 데이터가 기록됨
                try {
                    writeSafely(yamlText);
                    writtenSeq = seq;
                } catch (IOException e){
                    dirty = true; // 다음 주기에 다시 저장
                    e.printStackTrace();
                }
            }
        };

        if (BankSystem.getInstance().isEnabled()) {
            // 서버 가동 중: 파일 쓰는 작업만 백그라운드로 넘김
            Bukkit.getScheduler().runTaskAsynchronously(BankSystem.getInstance(), writeTask);
        } else {
            writeTask.run();
        }
    }

    // 쓰는 도중 서버가 꺼져도 bank.yml이 깨지지 않도록 임시 파일에 쓴 뒤 교체한다.
    private void writeSafely(String yamlText) throws IOException {
        Path target = dataFile.toPath();
        Path temp = target.resolveSibling("bank.yml.tmp");
        Files.writeString(temp, yamlText);
        try {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
    public File getDataFile() { return dataFile; }
    public ChequeSettings getChequeSettings() { return chequeSettings; }
    public HashMap<UUID, Long> getAccounts() { return accounts; }
    public YamlConfiguration getDataConfig() { return dataConfig; }
}