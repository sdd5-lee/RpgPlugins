package org.farmPlugin.jobs;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.jobs.tab.JobExpansion;
import org.farmPlugin.jobs.command.JobCommand;
import org.farmPlugin.jobs.config.GimmickManager;
import org.farmPlugin.jobs.jobdata.JobDataManager;
import org.farmPlugin.jobs.listener.*;

import java.util.Objects;

public final class JobAndBagPlugin extends JavaPlugin {
    private JobDataManager dataManager;
    private static JobAndBagPlugin instance;

    @Override
    public void onEnable() {
        getLogger().info("직업 시스템 및 가방 시스템 시작");
        instance = this;

        dataManager = new JobDataManager(this);
        GimmickManager gimmickManager = new GimmickManager(this);

        dataManager.loadAllData();


        JobCommand jobCommand = new JobCommand(this,dataManager, gimmickManager);
        if (getCommand("직업") != null){
            Objects.requireNonNull(getCommand("직업")).setExecutor(jobCommand);
            Objects.requireNonNull(getCommand("직업")).setTabCompleter(jobCommand);
        }else {
            getLogger().warning("'직업' 명령어가 plugin.yml에 등록되어 있지 않습니다!");
        }

        getServer().getPluginManager().registerEvents(new JobPassiveListener(dataManager,gimmickManager), this);
        getServer().getPluginManager().registerEvents(new JobItemListener(this, dataManager), this);


        // ==========================================
        // PlaceholderAPI 안전 연동
        // ==========================================
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new JobExpansion(this).register();
            getLogger().info("PlaceholderAPI 연동 성공! (%job_name%, %job_tier% 사용 가능)");
        } else {
            getLogger().warning("PlaceholderAPI를 찾을 수 없습니다. 탭 연동 기능이 비활성화됩니다.");
        }

        int intervalTicks = getConfig().getInt("autosave-interval-minutes", 5) * 60 * 20;
        org.bukkit.Bukkit.getScheduler().runTaskTimer(this, () -> {
            dataManager.saveAllDataAsync(this);
            getLogger().info("[자동저장] 직업/가방 데이터 자동 저장을 실행했습니다.");
        }, intervalTicks, intervalTicks);
    }

    @Override
    public void onDisable() {
        if (dataManager != null) {
            dataManager.saveAllData();
        }
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("직업 시스템 및 가방 시스템 종료");
    }

    public static JobAndBagPlugin getInstance(){
        return instance;
    }
    public JobDataManager getDataManager(){
        return this.dataManager;
    }
}