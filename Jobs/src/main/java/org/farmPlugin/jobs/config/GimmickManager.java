package org.farmPlugin.jobs.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.jobs.jobList.JobType;

import java.util.HashMap;
import java.util.Map;

public class GimmickManager {
    private final Map<JobType, Map<String, JobGimmick>> gimmickCache = new HashMap<>();

    public GimmickManager(JavaPlugin plugin) {
        plugin.saveDefaultConfig();
        loadGimmicks(plugin);
    }

    public void loadGimmicks(JavaPlugin plugin) {
        gimmickCache.clear();
        ConfigurationSection jobsSection = plugin.getConfig().getConfigurationSection("jobs");
        if (jobsSection == null) return;

        for (String jobStr : jobsSection.getKeys(false)) {
            try {
                JobType jobType = JobType.valueOf(jobStr);
                Map<String, JobGimmick> blockMap = new HashMap<>();
                ConfigurationSection blockSection = jobsSection.getConfigurationSection(jobStr);

                for (String keyStr : blockSection.getKeys(false)) {
                    // 키값 소문자 변환
                    String configKey = keyStr.toLowerCase();

                    // ★ 경로를 점(.)으로 합치지 않고, 해당 블록의 데이터를 담은 섹션 자체를 가져옴
                    ConfigurationSection itemSection = blockSection.getConfigurationSection(keyStr);
                    if (itemSection == null) continue;

                    // itemSection 안에서 바로 데이터 추출 (경로 꼬임 방지)
                    double luckyBox = itemSection.getDouble("luckybox_chance", 0.0);
                    String extraDrop = itemSection.getString("extra_drop");
                    double extraChance = itemSection.getDouble("extra_chance", 0.0);
                    double qualityChance = itemSection.getDouble("quality_chance", 0.0);

                    blockMap.put(configKey, new JobGimmick(luckyBox, extraDrop, extraChance, qualityChance));
                }
                gimmickCache.put(jobType, blockMap);
            } catch (Exception e) {
                plugin.getLogger().warning("기믹 로드 중 오류 발생: " + jobStr);
            }
        }
    }

    public JobGimmick getGimmick(JobType jobType, String namespacedKey) {
        Map<String, JobGimmick> blockMap = gimmickCache.get(jobType);
        return (blockMap != null) ? blockMap.get(namespacedKey.toLowerCase()) : null;
    }
}