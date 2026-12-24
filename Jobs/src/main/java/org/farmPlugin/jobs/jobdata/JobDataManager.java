package org.farmPlugin.jobs.jobdata;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.jobs.jobList.JobTier;
import org.farmPlugin.jobs.jobList.JobType;
import org.bukkit.Bukkit;
import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public class JobDataManager {

    private final JavaPlugin plugin;
    private final Map<UUID, PlayerJobData> jobCache = new HashMap<>(); // 메모리 캐시
    private File dataFile;
    private FileConfiguration dataConfig;

    public JobDataManager(JavaPlugin plugin) {
        this.plugin = plugin;
        setupDataFile();
        loadAllData();
    }

    // 파일 초기화 및 생성
    private void setupDataFile() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdir();
        }
        dataFile = new File(plugin.getDataFolder(), "player_jobs.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "데이터 파일을 생성할 수 없습니다!", e);
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
    }

    // 서버 시작 시 YML 파일에서 데이터를 HashMap으로 로드
    public void loadAllData() {
        jobCache.clear();
        if (dataConfig.getConfigurationSection("players") == null) return;

        for (String uuidStr : dataConfig.getConfigurationSection("players").getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);
                String jobStr = dataConfig.getString("players." + uuidStr + ".job");
                String tierStr = dataConfig.getString("players." + uuidStr + ".tier");

                JobType job = JobType.valueOf(jobStr);
                JobTier tier = JobTier.valueOf(tierStr);

                PlayerJobData data = new PlayerJobData(uuid, job, tier);
                jobCache.put(uuid, data);
            } catch (IllegalArgumentException | NullPointerException e) {
                plugin.getLogger().warning("데이터 로드 중 오류 발생 (잘못된 데이터 무시): " + uuidStr);
            }
        }
        plugin.getLogger().info("총 " + jobCache.size() + "명의 직업 데이터를 로드했습니다.");
    }

    // 서버 종료 시 HashMap의 데이터를 YML 파일로 저장
    public void saveAllData() {
        for (PlayerJobData data : jobCache.values()) {
            String path = "players." + data.getUuid().toString() + ".";
            dataConfig.set(path + "job", data.getCurrentJob().name());
            dataConfig.set(path + "tier", data.getCurrentTier().name());
        }
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "데이터를 저장할 수 없습니다!", e);
        }
    }
    public void saveAllDataAsync(JavaPlugin plugin) {
        // 1. 메인 스레드에서 YML config 객체에 값 세팅 (매우 빠름, 스레드 충돌 없음)
        for (PlayerJobData data : jobCache.values()) {
            String path = "players." + data.getUuid().toString() + ".";
            dataConfig.set(path + "job", data.getCurrentJob().name());
            dataConfig.set(path + "tier", data.getCurrentTier().name());
        }

        // 2. 무거운 물리적 디스크 쓰기(.save) 작업만 비동기로 넘겨서 서버 렉 방지
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                dataConfig.save(dataFile);
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "[자동저장] 직업 데이터를 저장할 수 없습니다!", e);
            }
        });
    }
    // 플레이어의 데이터 반환 (캐시에 없으면 null)
    public PlayerJobData getJobData(UUID uuid) {
        return jobCache.get(uuid);
    }

    // 플레이어 전직 처리 및 데이터 생성
    public void createOrUpdateJob(UUID uuid, JobType newJob) {
        PlayerJobData data = jobCache.get(uuid);
        if (data == null) {
            data = new PlayerJobData(uuid, newJob);
            jobCache.put(uuid, data);
        } else {
            data.updateJob(newJob);
        }
        saveAllDataAsync(plugin); // saveAllData() → saveAllDataAsync(plugin) 으로 교체
    }
}