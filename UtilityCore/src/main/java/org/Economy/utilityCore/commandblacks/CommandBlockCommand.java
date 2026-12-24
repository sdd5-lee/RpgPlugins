package org.Economy.utilityCore.commandblacks;

import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class CommandBlockCommand implements CommandExecutor, TabCompleter {

    private final CommandBlockManager commandBlockManager;

    public CommandBlockCommand(CommandBlockManager commandBlockManager) {
        this.commandBlockManager = commandBlockManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c이 명령어는 인게임 내에서 플레이어만 사용할 수 있습니다.");
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage("§e[명령어블럭 안내]");
            sender.sendMessage("§f/명령어블럭 등록 [명령어] §7- 바라보는 블록에 명령어 등록 (기존 것 덮어씀)");
            sender.sendMessage("§f/명령어블럭 추가 [명령어] §7- 바라보는 블록에 명령어 추가 (여러 개면 순서대로 실행)");
            sender.sendMessage("§f/명령어블럭 해제 §7- 바라보는 블록의 등록 해제");
            sender.sendMessage("§f/명령어블럭 목록 §7- 바라보는 블록에 등록된 명령어 확인");
            sender.sendMessage("§7치환자: {player} = 클릭한 플레이어 닉네임, {world} = 클릭한 플레이어의 월드");
            return true;
        }

        String subCommand = args[0];
        Block target = player.getTargetBlockExact(6);

        if (subCommand.equalsIgnoreCase("등록") || subCommand.equalsIgnoreCase("추가")) {
            if (args.length < 2) {
                player.sendMessage("§c사용법: /명령어블럭 " + subCommand + " [명령어]");
                return true;
            }
            if (target == null) {
                player.sendMessage("§c등록할 블록을 바라보고 사용해주세요. (사거리 6칸 이내)");
                return true;
            }

            String cmd = String.join(" ", Arrays.copyOfRange(args, 1, args.length));
            if (cmd.startsWith("/")) cmd = cmd.substring(1); // '/'를 붙여 입력해도 제거

            if (subCommand.equalsIgnoreCase("등록")) {
                commandBlockManager.registerBlock(target, new ArrayList<>(List.of(cmd)));
                player.sendMessage("§a블록에 명령어를 등록했습니다: §f/" + cmd);
            } else {
                commandBlockManager.addCommand(target, cmd);
                player.sendMessage("§a블록에 명령어를 추가했습니다: §f/" + cmd);
            }
            return true;
        }

        if (subCommand.equalsIgnoreCase("해제")) {
            if (target == null) {
                player.sendMessage("§c해제할 블록을 바라보고 사용해주세요. (사거리 6칸 이내)");
                return true;
            }
            boolean ok = commandBlockManager.unregisterBlock(target);
            player.sendMessage(ok ? "§a등록을 해제했습니다." : "§c등록되어 있지 않은 블록입니다.");
            return true;
        }

        if (subCommand.equalsIgnoreCase("목록")) {
            if (target == null) {
                player.sendMessage("§c확인할 블록을 바라보고 사용해주세요. (사거리 6칸 이내)");
                return true;
            }
            List<String> commands = commandBlockManager.getCommands(target);
            if (commands == null || commands.isEmpty()) {
                player.sendMessage("§c등록되어 있지 않은 블록입니다.");
                return true;
            }
            player.sendMessage("§e[등록된 명령어 목록]");
            for (int i = 0; i < commands.size(); i++) {
                player.sendMessage("§f" + (i + 1) + ". /" + commands.get(i));
            }
            return true;
        }

        return false;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        if (!sender.isOp()) return completions;

        if (args.length == 1) {
            completions.addAll(Arrays.asList("등록", "추가", "해제", "목록"));
            return completions.stream()
                    .filter(s -> s.startsWith(args[0]))
                    .collect(Collectors.toList());
        }

        return completions;
    }
}