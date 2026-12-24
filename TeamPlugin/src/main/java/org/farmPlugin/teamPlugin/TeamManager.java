package org.farmPlugin.teamPlugin;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public class TeamManager {
    private static final List<Team> teams = new ArrayList<>();

    private static File dataFile;
    private static YamlConfiguration dataConfig;

    // ==========================================
    // ⭐ 파일 저장 및 불러오기 (teams.yml)
    // ==========================================
    public static void loadTeams(JavaPlugin plugin) {
        dataFile = new File(plugin.getDataFolder(), "teams.yml");
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);

        if (dataConfig.contains("teams")) {
            for (String teamName : dataConfig.getConfigurationSection("teams").getKeys(false)) {
                String leader = dataConfig.getString("teams." + teamName + ".leader");
                List<String> members = dataConfig.getStringList("teams." + teamName + ".members");

                Team team = new Team(teamName, leader);
                team.getMembers().clear();
                team.getMembers().addAll(members);
                teams.add(team);
            }
        }
    }

    public static void saveTeams() {
        if (dataConfig == null || dataFile == null) return;

        dataConfig.set("teams", null);
        for (Team team : teams) {
            dataConfig.set("teams." + team.getName() + ".leader", team.getLeader());
            dataConfig.set("teams." + team.getName() + ".members", team.getMembers());
        }
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
    // ==========================================
    // Getter 모음
    // ==========================================
    public static List<Team> getAllTeams() { return teams; }

    public static Team getTeamByName(String name) {
        for (Team team : teams) {
            if (team.getName().equalsIgnoreCase(name)) return team;
        }
        return null;
    }

    public static Team getPlayerTeam(Player player) {
        for (Team team : teams) {
            if (team.getMembers().contains(player.getName())) return team;
        }
        return null;
    }

    // ==========================================
    // 커스텀 팀 제어 로직 (스코어보드 충돌 제거됨)
    // ==========================================
    public static void createTeam(Team team) {
        teams.add(team);
    }

    public static void disbandTeam(Team team) {
        teams.remove(team);
    }

    public static void joinTeam(Team team, Player player) {
        team.addMember(player.getName());
    }

    public static void leaveTeam(Team team, Player player) {
        team.removeMember(player.getName());
    }

    public static void renameTeam(Team team, String newName) {
        team.setName(newName);
    }
}