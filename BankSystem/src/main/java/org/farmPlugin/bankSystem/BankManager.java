package org.farmPlugin.bankSystem;

import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class BankManager {
    private final HashMap<UUID, Long> accounts = new HashMap<>();

    private File dataFile;
    private YamlConfiguration dataConfig;
    private FileConfiguration settings;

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
    }
    public void withdraw(UUID uuid, Long money){
        setMoney(uuid, getMoney(uuid) - money);
    }

    // ==========================================
    // 데이터 및 설정 로드, 세이브
    // ==========================================
    public void loadBank(JavaPlugin plugin) {
        plugin.saveDefaultConfig();
        settings = plugin.getConfig();

        dataFile = new File(plugin.getDataFolder(), "bank.yml");
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
        if (dataConfig.contains("accounts")){
            for (String uuidStr : dataConfig.getConfigurationSection("accounts").getKeys(false)){
                accounts.put(UUID.fromString(uuidStr), dataConfig.getLong("accounts." + uuidStr));
            }
        }
    }

    public void saveBank() {
        // 1. 메인 스레드에서 메모리 데이터를 config 객체에 세팅
        for (Map.Entry<UUID, Long> entry : accounts.entrySet()){
            dataConfig.set("accounts." + entry.getKey().toString(), entry.getValue());
        }

        String yamlText = dataConfig.saveToString();

        if (BankSystem.getInstance().isEnabled()) {
            // 서버 가동 중: 파일 쓰는 작업만 백그라운드로 넘김
            Bukkit.getScheduler().runTaskAsynchronously(BankSystem.getInstance(), () -> {
                try {
                    java.nio.file.Files.writeString(dataFile.toPath(), yamlText);
                } catch (IOException e){
                    e.printStackTrace();
                }
            });
        } else {
            try {
                java.nio.file.Files.writeString(dataFile.toPath(), yamlText);
            } catch (IOException e){
                e.printStackTrace();
            }
        }
    }
    public File getDataFile() { return dataFile; }
    public FileConfiguration getSettings() { return settings; }
    public HashMap<UUID, Long> getAccounts() { return accounts; }
    public YamlConfiguration getDataConfig() { return dataConfig; }
}