package org.farmPlugin.teamPlugin;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public class TeamPlugin extends JavaPlugin {
    private static TeamPlugin instance;

    @Override
    public void onEnable() {
        instance = this;

        TeamManager.loadTeams(this);
        if (getCommand("팀") != null) {
            getCommand("팀").setExecutor(new TeamCommand());
        }

        // ==========================================
        // ★ 팀데스매치(임시 팀/킬스코어) 등록 - 기존 팀 데이터와 완전 별개 ★
        // ==========================================
        Bukkit.getPluginManager().registerEvents(new TDMListener(), this);
        if (getCommand("팀데스매치") != null) {
            getCommand("팀데스매치").setExecutor(new TDMCommand());
        }

        // ==========================================
        // ★ PlaceholderAPI 안전 연동 (수정된 부분) ★
        // ==========================================
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new TeamExpansion().register();
            getLogger().info("PlaceholderAPI 연동 성공! (%team_name% 등 사용 가능)");
        } else {
            getLogger().warning("PlaceholderAPI를 찾을 수 없습니다. 탭 연동 기능이 비활성화됩니다.");
        }

        getLogger().info("서버 통합 팀(파티) 시스템이 활성화되었습니다!");
    }

    @Override
    public void onDisable() {
        TeamManager.saveTeams();
        getServer().getScheduler().cancelTasks(this);
        getLogger().info("팀 시스템 종료 중...");
    }

    public static TeamPlugin getInstance() {
        return instance;
    }
}