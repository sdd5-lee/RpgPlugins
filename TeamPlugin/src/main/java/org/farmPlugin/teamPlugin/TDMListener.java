package org.farmPlugin.teamPlugin;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TDMListener implements Listener {

    private static final String OBJECTIVE_NAME = "tdm_board";

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (!TDMManager.isActive()) return;

        Player victim = event.getEntity();
        TDMManager.TDMTeam victimTeam = TDMManager.getTeam(victim);

        if (victimTeam != null) {
            TDMManager.addDeath(victim);
        }

        Player killer = victim.getKiller();
        if (killer != null) {
            TDMManager.TDMTeam killerTeam = TDMManager.getTeam(killer);
            if (killerTeam != null && victimTeam != null && killerTeam != victimTeam) {
                TDMManager.addKill(killer);
            }
        }
        
        updateAllScoreboards();
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (TDMManager.isActive() && TDMManager.getTeam(player) != null) {
            TDMManager.removePlayer(player);
            clearScoreboard(player);
        }
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (TDMManager.isActive() && TDMManager.getTeam(player) != null) {
            org.bukkit.Bukkit.getScheduler().runTaskLater(
                org.bukkit.plugin.java.JavaPlugin.getProvidingPlugin(TDMListener.class), 
                () -> {
                    if (player.isOnline()) {
                        updateScoreboard(player);
                    }
                }, 
                5L
            );
        }
    }

    public static void updateAllScoreboards() {
        for (UUID uuid : TDMManager.getParticipants()) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                updateScoreboard(player);
            }
        }
    }

    public static void updateScoreboard(Player player) {
        if (!TDMManager.isActive()) return;
        
        TDMManager.TDMTeam myTeam = TDMManager.getTeam(player);
        if (myTeam == null) return;

        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager == null) return;

        Scoreboard board = player.getScoreboard();
        if (board.equals(manager.getMainScoreboard())) {
            board = manager.getNewScoreboard();
            player.setScoreboard(board);
        }

        Objective objective = board.getObjective(OBJECTIVE_NAME);
        if (objective == null) {
            // 처음 띄울 때만 새로 만들기
            objective = board.registerNewObjective(OBJECTIVE_NAME, "dummy", ChatColor.GOLD + "팀 데스매치");
            objective.setDisplaySlot(DisplaySlot.SIDEBAR);
        } else {
            // ★ 1.21.1 스코어보드 증발 버그 해결 구문 ★
            // 판을 부수지(unregister) 않고 기존에 적힌 글자(엔트리)들만 리셋합니다.
            for (String entry : board.getEntries()) {
                board.resetScores(entry);
            }
        }

        org.bukkit.scoreboard.Team redTeam = board.getTeam("RED");
        if (redTeam == null) redTeam = board.registerNewTeam("RED");
        redTeam.setColor(ChatColor.RED);
        redTeam.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY, org.bukkit.scoreboard.Team.OptionStatus.FOR_OTHER_TEAMS);

        org.bukkit.scoreboard.Team blueTeam = board.getTeam("BLUE");
        if (blueTeam == null) blueTeam = board.registerNewTeam("BLUE");
        blueTeam.setColor(ChatColor.BLUE);
        blueTeam.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY, org.bukkit.scoreboard.Team.OptionStatus.FOR_OTHER_TEAMS);

        for (UUID uuid : TDMManager.getParticipants()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) {
                TDMManager.TDMTeam targetTeam = TDMManager.getTeam(p);
                if (targetTeam == TDMManager.TDMTeam.RED) {
                    redTeam.addEntry(p.getName());
                } else if (targetTeam == TDMManager.TDMTeam.BLUE) {
                    blueTeam.addEntry(p.getName());
                }
            }
        }

        int line = 15;
        
        String teamColor = myTeam == TDMManager.TDMTeam.RED ? ChatColor.RED.toString() : ChatColor.BLUE.toString();
        String teamName = myTeam == TDMManager.TDMTeam.RED ? "레드" : "블루";
        setScore(objective, ChatColor.YELLOW + "팀 : " + teamColor + teamName, line--);
        
        int myKills = TDMManager.getKills(player.getUniqueId());
        int myDeaths = TDMManager.getDeaths(player.getUniqueId());
        setScore(objective, ChatColor.WHITE + "내 스코어: " + ChatColor.GREEN + myKills + "K " + ChatColor.RED + myDeaths + "D", line--);
        
        setScore(objective, "§1", line--);

        setScore(objective, ChatColor.GREEN + "[킬 스코어]", line--);
        int redScore = TDMManager.getTeamKillScore(TDMManager.TDMTeam.RED);
        int blueScore = TDMManager.getTeamKillScore(TDMManager.TDMTeam.BLUE);
        setScore(objective, ChatColor.RED + "레드팀 : " + ChatColor.WHITE + redScore + "킬", line--);
        setScore(objective, ChatColor.BLUE + "블루팀 : " + ChatColor.WHITE + blueScore + "킬", line--);

        setScore(objective, "§2", line--);

        setScore(objective, ChatColor.GREEN + "[개인 킬 순위]", line--);
        List<Map.Entry<UUID, Integer>> topKillers = TDMManager.getTopKillers(3);
        
        int rank = 1;
        for (Map.Entry<UUID, Integer> entry : topKillers) {
            UUID targetUuid = entry.getKey();
            String playerName = "알수없음";
            Player p = Bukkit.getPlayer(targetUuid);
            
            if (p != null) {
                playerName = p.getName();
            } else {
                playerName = Bukkit.getOfflinePlayer(targetUuid).getName();
            }
            
            if (playerName.length() > 6) {
                playerName = playerName.substring(0, 6) + "...";
            }
            
            TDMManager.TDMTeam targetTeam = TDMManager.getTeam(targetUuid);
            ChatColor nameColor = ChatColor.WHITE; 
            
            if (targetTeam == TDMManager.TDMTeam.RED) {
                nameColor = ChatColor.RED;
            } else if (targetTeam == TDMManager.TDMTeam.BLUE) {
                nameColor = ChatColor.BLUE;
            }
            
            int kills = entry.getValue();
            int deaths = TDMManager.getDeaths(targetUuid);
            
            String rankLine = ChatColor.YELLOW + String.valueOf(rank) + ". " 
                            + nameColor + playerName + ChatColor.WHITE + " - " 
                            + ChatColor.GREEN + kills + "K " 
                            + ChatColor.RED + deaths + "D";
                            
            setScore(objective, rankLine, line--);
            rank++;
        }
    }

    private static void setScore(Objective objective, String text, int score) {
        objective.getScore(text).setScore(score);
    }

    public static void clearScoreboard(Player player) {
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        if (manager == null) return;
        player.setScoreboard(manager.getMainScoreboard());
    }
}