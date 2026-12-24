package org.farmPlugin.teamPlugin;

import org.bukkit.entity.Player;

import java.util.*;

public class TDMManager {

    public enum TDMTeam { RED, BLUE }

    private static final Map<UUID, TDMTeam> playerTeams = new HashMap<>();
    private static final Map<TDMTeam, Integer> teamKillScores = new HashMap<>();
    private static final Map<UUID, Integer> playerKills = new HashMap<>();
    private static final Map<UUID, Integer> playerDeaths = new HashMap<>();

    private static boolean active = false;

    public static boolean isActive() {
        return active;
    }

    public static void startGame() {
        active = true;
        playerTeams.clear();
        teamKillScores.clear();
        playerKills.clear();
        playerDeaths.clear();
        teamKillScores.put(TDMTeam.RED, 0);
        teamKillScores.put(TDMTeam.BLUE, 0);
    }

    public static void endGame() {
        active = false;
        playerTeams.clear();
        teamKillScores.clear();
        playerKills.clear();
        playerDeaths.clear();
    }

    public static void setTeam(Player player, TDMTeam team) {
        UUID uuid = player.getUniqueId();
        playerTeams.put(uuid, team);
        playerKills.putIfAbsent(uuid, 0);
        playerDeaths.putIfAbsent(uuid, 0);
    }

    public static void removePlayer(Player player) {
        playerTeams.remove(player.getUniqueId());
    }

    public static TDMTeam getTeam(Player player) {
        return playerTeams.get(player.getUniqueId());
    }

    // [추가] UUID로 팀을 가져오는 메서드 (스코어보드 순위표 색상 적용용)
    public static TDMTeam getTeam(UUID uuid) {
        return playerTeams.get(uuid);
    }

    public static Set<UUID> getParticipants() {
        return playerTeams.keySet();
    }

    public static void addKill(Player killer) {
        TDMTeam team = getTeam(killer);
        if (team == null) return;
        teamKillScores.put(team, teamKillScores.getOrDefault(team, 0) + 1);
        UUID uuid = killer.getUniqueId();
        playerKills.put(uuid, playerKills.getOrDefault(uuid, 0) + 1);
    }

    public static void addDeath(Player victim) {
        UUID uuid = victim.getUniqueId();
        playerDeaths.put(uuid, playerDeaths.getOrDefault(uuid, 0) + 1);
    }

    public static int getTeamKillScore(TDMTeam team) {
        return teamKillScores.getOrDefault(team, 0);
    }

    public static int getKills(UUID uuid) {
        return playerKills.getOrDefault(uuid, 0);
    }

    public static int getDeaths(UUID uuid) {
        return playerDeaths.getOrDefault(uuid, 0);
    }

    public static List<Map.Entry<UUID, Integer>> getTopKillers(int limit) {
        List<Map.Entry<UUID, Integer>> list = new ArrayList<>(playerKills.entrySet());
        list.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        if (list.size() > limit) {
            return list.subList(0, limit);
        }
        return list;
    }
}