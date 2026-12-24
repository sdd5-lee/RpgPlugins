package org.Economy.utilityCore.itembook.command;

import org.Economy.utilityCore.itembook.manager.RewardTableManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.util.StringUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class RewardTableCommand implements CommandExecutor, TabCompleter {
    private final RewardTableManager tm;

    private static final List<String> SUB_COMMANDS = List.of("생성", "삭제", "수정");
    // 탭 눌렀을 때 기존 테이블 이름 목록을 보여줄 서브커맨드
    private static final List<String> TABLE_ARG_SUBS = List.of("삭제", "수정");

    public RewardTableCommand(RewardTableManager tm) {
        this.tm = tm;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p) || !p.hasPermission("utilitycore.admin")) {
            sender.sendMessage("§c권한이 없거나 플레이어만 사용할 수 있습니다.");
            return true;
        }

        if (args.length < 2) {
            p.sendMessage("§c사용법: /보상테이블 [생성|삭제|수정] [이름]");
            return true;
        }

        String sub = args[0];
        String name = args[1];

        switch (sub) {
            case "생성" -> {
                if (tm.createTable(name)) p.sendMessage("§a보상테이블 [" + name + "] 생성 완료.");
                else p.sendMessage("§c이미 존재하는 테이블입니다.");
            }
            case "삭제" -> {
                if (tm.deleteTable(name)) p.sendMessage("§c보상테이블 [" + name + "] 삭제 완료.");
                else p.sendMessage("§c존재하지 않는 테이블입니다.");
            }
            case "수정" -> {
                if (tm.getTableList().contains(name)) tm.openEditGUI(p, name);
                else p.sendMessage("§c존재하지 않는 테이블입니다.");
            }
            default -> p.sendMessage("§c알 수 없는 명령어입니다.");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("utilitycore.admin")) return Collections.emptyList();

        if (args.length == 1) {
            return partialMatch(SUB_COMMANDS, args[0]);
        }
        if (args.length == 2 && TABLE_ARG_SUBS.contains(args[0])) {
            return partialMatch(tm.getTableList(), args[1]);
        }
        return Collections.emptyList();
    }

    private List<String> partialMatch(List<String> options, String input) {
        List<String> result = new ArrayList<>();
        StringUtil.copyPartialMatches(input, options, result);
        Collections.sort(result);
        return result;
    }
}