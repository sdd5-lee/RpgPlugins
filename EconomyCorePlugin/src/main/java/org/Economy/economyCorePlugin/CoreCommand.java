package org.Economy.economyCorePlugin;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class CoreCommand implements CommandExecutor, TabCompleter {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        // 관리자(OP) 권한 확인
        if (!sender.isOp()) {
            sender.sendMessage("§c이 명령어를 사용할 권한이 없습니다.");
            return true;
        }

        // 명령어만 쳤을 때 도움말 출력
        if (args.length == 0) {
            sender.sendMessage("§e§l[ 코어 시스템 관리 ]");
            sender.sendMessage("§f/코어 타이머 시작 <초> §7- 보스바 타이머를 시작합니다.");
            sender.sendMessage("§f/코어 타이머 종료 §7- 진행 중인 타이머를 즉시 중지합니다.");
            return true;
        }

        if (args[0].equalsIgnoreCase("타이머")) {
            if (args.length > 1 && args[1].equalsIgnoreCase("시작")) {
                if (args.length < 3) {
                    sender.sendMessage("§c초 단위를 입력해주세요! (예: /코어 타이머 시작 300)");
                    return true;
                }

                try {
                    int seconds = Integer.parseInt(args[2]);
                    // ★ 아까 메인 클래스에 만든 타이머 시작 메서드 호출!
                    EconomyCorePlugin.getInstance().startEventTimer(seconds);

                    sender.sendMessage("§a성공적으로 §e" + seconds + "초§a 타이머를 시작했습니다!");
                    // 서버 전체에 알림 띄우기 (선택 사항)
                    org.bukkit.Bukkit.broadcastMessage("§b[알림] §f관리자가 새로운 이벤트를 시작했습니다!");

                } catch (NumberFormatException e) {
                    sender.sendMessage("§c시간은 숫자만 입력해주세요!");
                }
                return true;

            } else if (args.length > 1 && args[1].equalsIgnoreCase("종료")) {
                // ★ 타이머 정지 메서드 호출
                EconomyCorePlugin.getInstance().stopEventTimer();
                sender.sendMessage("§c타이머를 강제로 종료했습니다.");
                return true;
            }
        }

        return false;
    }

    // [Tab] 키를 눌렀을 때 자동 완성 기능
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        List<String> completions = new ArrayList<>();
        if (!sender.isOp()) return completions; // 관리자만 자동완성 보임

        if (args.length == 1) {
            completions.add("타이머");
        } else if (args.length == 2 && args[0].equalsIgnoreCase("타이머")) {
            completions.add("시작");
            completions.add("종료");
        } else if (args.length == 3 && args[1].equalsIgnoreCase("시작")) {
            completions.add("<초>");
            completions.add("60");
            completions.add("300");
            completions.add("600");
        }
        return completions;
    }
}