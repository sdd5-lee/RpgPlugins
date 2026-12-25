package org.Economy.utilityCore.command;

import org.Economy.utilityCore.ItemGiver;
import org.Economy.utilityCore.manager.RandomBoxManager;
import org.Economy.utilityCore.manager.RandomBoxManager.BoxItem;
import org.Economy.utilityCore.manager.RandomBoxBlockManager;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

public class RandomBoxCommand implements CommandExecutor, TabCompleter {

    private final RandomBoxManager boxManager;
    private final RandomBoxBlockManager blockManager;

    public RandomBoxCommand(RandomBoxManager boxManager, RandomBoxBlockManager blockManager) {
        this.boxManager = boxManager;
        this.blockManager = blockManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage("§e[랜덤상자 명령어 안내]");
            sender.sendMessage("§f/랜덤상자 만들기 [상자이름]");
            sender.sendMessage("§f/랜덤상자 수정 [상자이름]");
            sender.sendMessage("§f/랜덤상자 확률 [상자이름] §7- 아이템마다 나올 확률 보기");
            sender.sendMessage("§f/랜덤상자 확률 [상자이름] [번호] [가중치] §7- 가중치가 클수록 잘 나옴");
            sender.sendMessage("§f/랜덤상자 삭제 [상자이름]");
            sender.sendMessage("§f/랜덤상자 목록");
            sender.sendMessage("§f/랜덤상자 주기 [상자이름] [수량]");
            sender.sendMessage("§f/랜덤상자 블록등록 [상자이름] [비용] §7- 바라보는 블록을 뽑기 상자로 등록");
            sender.sendMessage("§f/랜덤상자 블록해제 §7- 바라보는 블록의 등록 해제");
            return true;
        }

        String subCommand = args[0];

        // 1. 만들기 명령어
        if (subCommand.equalsIgnoreCase("만들기")) {
            if (args.length < 2) {
                sender.sendMessage("§c사용법: /랜덤상자 만들기 [상자이름]");
                return true;
            }
            String boxName = args[1];
            if (boxManager.createBox(boxName)) {
                sender.sendMessage("§a[랜덤상자] 빈 랜덤상자 '" + boxName + "'이 생성되었습니다. '/랜덤상자 수정 " + boxName + "'으로 아이템을 채우세요.");
            } else {
                sender.sendMessage("§c이미 존재하는 랜덤상자 이름입니다.");
            }
            return true;
        }

        // 2. 수정 명령어
        if (subCommand.equalsIgnoreCase("수정")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§c플레이어만 상자를 수정할 수 있습니다.");
                return true;
            }
            if (args.length < 2) {
                player.sendMessage("§c사용법: /랜덤상자 수정 [상자이름]");
                return true;
            }
            String boxName = args[1];
            if (!boxManager.exists(boxName)) {
                player.sendMessage("§c존재하지 않는 랜덤상자입니다.");
                return true;
            }
            boxManager.openEditGUI(player, boxName);
            return true;
        }

        if (subCommand.equalsIgnoreCase("확률")) {
            if (args.length != 2 && args.length != 4) {
                sender.sendMessage("§c사용법: /랜덤상자 확률 [상자이름] 또는 /랜덤상자 확률 [상자이름] [번호] [가중치]");
            } else if (!boxManager.exists(args[1])) {
                sender.sendMessage("§c존재하지 않는 랜덤상자입니다.");
            } else if (args.length == 2) {
                showChances(sender, args[1]);
            } else {
                setWeight(sender, args[1], args[2], args[3]);
            }
            return true;
        }

        if (subCommand.equalsIgnoreCase("삭제")) {
            if (args.length < 2) {
                sender.sendMessage("§c사용법: /랜덤상자 삭제 [상자이름]");
                return true;
            }
            sender.sendMessage(boxManager.deleteBox(args[1])
                    ? "§a[랜덤상자] '" + args[1] + "' 상자를 지웠습니다."
                    : "§c존재하지 않는 랜덤상자입니다.");
            return true;
        }

        if (subCommand.equalsIgnoreCase("목록")) {
            sender.sendMessage("§e[랜덤상자 목록] §f" + (boxManager.getBoxNames().isEmpty() ? "없음" : String.join(", ", boxManager.getBoxNames())));
            return true;
        }

        // 3. 주기 명령어
        if (subCommand.equalsIgnoreCase("주기")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§c플레이어 상태에서만 수행 가능합니다.");
                return true;
            }
            if (args.length < 3) {
                player.sendMessage("§c사용법: /랜덤상자 주기 [상자이름] [수량]");
                return true;
            }
            String boxName = args[1];
            int amount;
            try {
                amount = Integer.parseInt(args[2]);
            } catch (NumberFormatException e) {
                player.sendMessage("§c수량은 숫자로만 입력해주세요.");
                return true;
            }

            if (!boxManager.exists(boxName)) {
                player.sendMessage("§c존재하지 않는 랜덤상자입니다.");
                return true;
            }

            ItemStack boxItem = boxManager.createBoxItem(boxName, amount);
            ItemGiver.give(player, boxItem, "랜덤상자");
            player.sendMessage("§a[랜덤상자] " + boxName + " 상자를 " + amount + "개 지급받았습니다.");
            return true;
        }

        // 4. 블록등록 명령어
        if (subCommand.equalsIgnoreCase("블록등록")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§c플레이어만 사용할 수 있습니다.");
                return true;
            }
            if (args.length < 3) {
                player.sendMessage("§c사용법: /랜덤상자 블록등록 [상자이름] [비용]");
                return true;
            }
            String boxName = args[1];
            if (!boxManager.exists(boxName)) {
                player.sendMessage("§c존재하지 않는 랜덤상자입니다.");
                return true;
            }

            long cost;
            try {
                cost = Long.parseLong(args[2]);
            } catch (NumberFormatException e) {
                player.sendMessage("§c비용은 숫자로 입력해주세요. (무료면 0 입력)");
                return true;
            }

            Block target = player.getTargetBlockExact(6);
            if (target == null) {
                player.sendMessage("§c등록할 블록을 바라보고 사용해주세요. (사거리 6칸 이내)");
                return true;
            }

            boolean ok = blockManager.registerBlock(target, boxName, cost);
            player.sendMessage(ok
                    ? "§a해당 블록을 §e" + boxName + "§a 뽑기 상자로 등록했습니다. (비용: " + cost + "원)"
                    : "§c이미 다른 상자가 등록되어 있는 블록입니다.");
            return true;
        }

        // 5. 블록해제 명령어
        if (subCommand.equalsIgnoreCase("블록해제")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§c플레이어만 사용할 수 있습니다.");
                return true;
            }

            Block target = player.getTargetBlockExact(6);
            if (target == null) {
                player.sendMessage("§c해제할 블록을 바라보고 사용해주세요. (사거리 6칸 이내)");
                return true;
            }

            boolean ok = blockManager.unregisterBlock(target);
            player.sendMessage(ok ? "§a등록을 해제했습니다." : "§c등록되어 있지 않은 블록입니다.");
            return true;
        }

        return false;
    }

    private void showChances(CommandSender sender, String boxName) {
        List<BoxItem> items = boxManager.getItems(boxName);
        sender.sendMessage("§e[랜덤상자 " + boxName + "] §f" + items.size() + "칸");
        for (int i = 0; i < items.size(); i++) {
            BoxItem item = items.get(i);
            sender.sendMessage("§7" + (i + 1) + ". " + item.name() + " §7x" + item.item().getAmount()
                    + " §8| §7가중치 §f" + item.weight() + " §8| §e" + boxManager.getChance(boxName, item));
        }
    }

    private void setWeight(CommandSender sender, String boxName, String number, String weight) {
        List<BoxItem> items = boxManager.getItems(boxName);
        try {
            int index = Integer.parseInt(number) - 1;
            if (index < 0 || index >= items.size()) throw new NumberFormatException();
            boxManager.setWeight(boxName, index, items.get(index), RandomBoxManager.parseWeight(weight));
            showChances(sender, boxName);
        } catch (NumberFormatException e) {
            sender.sendMessage("§c번호는 1부터 " + items.size() + "까지 쓸 수 있습니다.");
        } catch (IllegalArgumentException e) {
            sender.sendMessage("§c" + e.getMessage());
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        if (!sender.isOp()) return completions;

        if (args.length == 1) {
            completions.addAll(Arrays.asList("만들기", "수정", "확률", "삭제", "목록", "주기", "블록등록", "블록해제"));
        } else if (args.length == 2) {
            if (args[0].equalsIgnoreCase("수정") || args[0].equalsIgnoreCase("확률") || args[0].equalsIgnoreCase("삭제") || args[0].equalsIgnoreCase("주기") || args[0].equalsIgnoreCase("블록등록")) {
                completions.addAll(boxManager.getBoxNames());
            }
        } else if (args.length == 3) {
            if (args[0].equalsIgnoreCase("주기")) {
                completions.addAll(Arrays.asList("1", "10", "64"));
            } else if (args[0].equalsIgnoreCase("블록등록")) {
                completions.addAll(Arrays.asList("0", "1000", "5000"));
            }
        }

        return completions.stream()
                .filter(s -> s.startsWith(args[args.length - 1]))
                .collect(Collectors.toList());
    }
}