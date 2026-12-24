package org.farmPlugin.teamPlugin;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class TDMCommand implements CommandExecutor, TabCompleter {

    // ==========================================
    // 명령어 실행 (기존 로직 유지)
    // ==========================================
    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage("§c사용법: /팀데스매치 [시작|종료|레드|블루|점수] (닉네임)");
            return true;
        }

        switch (args[0]) {
            case "시작": {
                TDMManager.startGame();
                sender.sendMessage("§a[팀데스매치] 게임을 시작했습니다. 이제 /팀데스매치 레드|블루 [닉네임]으로 팀을 배정하세요.");
                return true;
            }

            case "종료": {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    TDMListener.clearScoreboard(p);
                }
                TDMManager.endGame();
                sender.sendMessage("§c[팀데스매치] 게임을 종료하고 모든 데이터를 초기화했습니다.");
                return true;
            }

            case "레드":
            case "블루": {
                if (!TDMManager.isActive()) {
                    sender.sendMessage("§c[팀데스매치] 먼저 /팀데스매치 시작 을 입력해주세요.");
                    return true;
                }
                if (args.length < 2) {
                    sender.sendMessage("§c사용법: /팀데스매치 " + args[0] + " [닉네임]");
                    return true;
                }

                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    sender.sendMessage("§c해당 플레이어를 찾을 수 없습니다. (온라인 상태여야 합니다)");
                    return true;
                }

                TDMManager.TDMTeam team = args[0].equals("레드") ? TDMManager.TDMTeam.RED : TDMManager.TDMTeam.BLUE;
                TDMManager.setTeam(target, team);

                TDMListener.updateAllScoreboards();

                sender.sendMessage("§a[팀데스매치] " + target.getName() + " 님을 " + args[0] + "팀으로 배정했습니다.");
                target.sendMessage("§a[팀데스매치] 당신은 " + (team == TDMManager.TDMTeam.RED ? "§c레드" : "§9블루") + "§a팀입니다!");
                return true;
            }

            case "점수": {
                int red = TDMManager.getTeamKillScore(TDMManager.TDMTeam.RED);
                int blue = TDMManager.getTeamKillScore(TDMManager.TDMTeam.BLUE);
                sender.sendMessage("§c레드팀: " + red + "킬 §f/ §9블루팀: " + blue + "킬");
                return true;
            }

            default:
                sender.sendMessage("§c사용법: /팀데스매치 [시작|종료|레드|블루|점수] (닉네임)");
                return true;
        }
    }

    // ==========================================
    // 탭 자동완성 로직 (추가된 부분)
    // ==========================================
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        // 1. 첫 번째 인자 자동완성 (/팀데스매치 [여기])
        if (args.length == 1) {
            List<String> subCommands = Arrays.asList("시작", "종료", "레드", "블루", "점수");
            // 사용자가 입력 중인 글자로 시작하는 명령어만 필터링하여 추천
            for (String subCommand : subCommands) {
                if (subCommand.startsWith(args[0])) {
                    completions.add(subCommand);
                }
            }
            return completions;
        }

        // 2. 두 번째 인자 자동완성 (/팀데스매치 레드/블루 [여기])
        if (args.length == 2) {
            if (args[0].equals("레드") || args[0].equals("블루")) {
                // 접속 중인 플레이어 닉네임 추천
                for (Player p : Bukkit.getOnlinePlayers()) {
                    // 대소문자 구분 없이 입력 중인 닉네임 필터링
                    if (p.getName().toLowerCase().startsWith(args[1].toLowerCase())) {
                        completions.add(p.getName());
                    }
                }
                return completions;
            }
        }

        // 조건에 맞지 않으면 빈 리스트 반환
        return completions;
    }
}