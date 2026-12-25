package org.rpg.rpgCore.command;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.ClaimResult;
import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.core.CoreService;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** /코어관리 */
public final class CoreCommand implements TabExecutor {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

    private final CoreService service;
    private final Map<String, ConditionSet> conditions;
    private final Map<String, RewardSet> rewards;

    /** 묶음은 서버가 다 켜진 뒤에 채워지므로 지도 자체를 받는다. */
    public CoreCommand(CoreService service, Map<String, ConditionSet> conditions, Map<String, RewardSet> rewards) {
        this.service = service;
        this.conditions = conditions;
        this.rewards = rewards;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length < 2) {
            sendHelp(sender);
            return true;
        }
        if (args[0].equals("보관")) {
            store(sender, args[1]);
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage("§c접속 중인 유저가 아닙니다: " + args[1]);
            return true;
        }
        switch (args[0]) {
            case "보상" -> reward(sender, target, args);
            case "조건" -> condition(sender, target, args);
            case "출처" -> claims(sender, target, args);
            case "전투" -> sender.sendMessage("§e" + target.getName() + "§f: " + (service.isInCombat(target)
                    ? "전투 중 (" + service.combatSecondsLeft(target) + "초 남음)" : "전투 중이 아님"));
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§e/코어관리 보상 <유저> <보상 묶음> [출처] §7- 출처를 적으면 한 번만 줍니다.");
        sender.sendMessage("§e/코어관리 조건 <유저> <조건 묶음> §7- 무엇이 모자란지 봅니다.");
        sender.sendMessage("§e/코어관리 출처 <유저> [지우기 <출처>] §7- 받은 보상 기록을 봅니다.");
        sender.sendMessage("§e/코어관리 보관 <유저> §7- 손에 든 아이템을 유저의 보관함에 넣습니다.");
        sender.sendMessage("§e/코어관리 전투 <유저> §7- 전투 중인지 봅니다.");
    }

    private void reward(CommandSender sender, Player target, String[] args) {
        RewardSet set = args.length >= 3 ? rewards.get(args[2]) : null;
        if (set == null) {
            sender.sendMessage("§c쓸 수 있는 보상 묶음이 아닙니다. 설정이 잘못됐으면 서버 로그에 이유가 있습니다.");
        } else if (args.length >= 4) {
            boolean accepted = service.claimOnce(target, args[3], args[2], set) == ClaimResult.ACCEPTED;
            sender.sendMessage(accepted ? "§a" + target.getName() + "에게 " + args[2] + "을(를) 줍니다. 출처: " + args[3]
                    : "§c" + target.getName() + "은(는) " + args[3] + "에서 이미 보상을 받았습니다.");
        } else if (set.needsSource()) {
            sender.sendMessage("§c이 묶음에는 한 번만 줄 수 있는 보상이 있습니다. 출처를 적어 주세요. 예: /코어관리 보상 " + target.getName() + " " + args[2] + " test:1");
        } else {
            service.giveRewards(target, set, args[2]);
            sender.sendMessage("§a" + target.getName() + "에게 " + args[2] + "을(를) 줬습니다.");
        }
    }

    private void condition(CommandSender sender, Player target, String[] args) {
        ConditionSet set = args.length >= 3 ? conditions.get(args[2]) : null;
        if (set == null) {
            sender.sendMessage("§c쓸 수 있는 조건 묶음이 아닙니다. 설정이 잘못됐으면 서버 로그에 이유가 있습니다.");
            return;
        }
        List<String> unmet = set.unmet(target);
        sender.sendMessage(unmet.isEmpty() ? "§a" + target.getName() + "은(는) 조건을 모두 만족합니다." : "§c모자란 조건:");
        unmet.forEach(line -> sender.sendMessage("§7- §f" + line));
    }

    private void claims(CommandSender sender, Player target, String[] args) {
        if (args.length >= 4 && args[2].equals("지우기")) {
            sender.sendMessage(service.forgetClaim(target, args[3]) ? "§a지웠습니다. 다시 받을 수 있습니다: " + args[3]
                    + " §7(스탯 포인트는 RpgStat에 기록이 남아 다시 주지 않습니다)" : "§c받은 기록이 없습니다: " + args[3]);
            return;
        }
        Map<String, Long> claims = service.claims(target);
        sender.sendMessage("§e" + target.getName() + "§f이(가) 받은 출처: " + (claims.isEmpty() ? "없음" : claims.size() + "개"));
        claims.forEach((source, time) -> sender.sendMessage("§7" + DATE.format(Instant.ofEpochMilli(time)) + " §f" + source));
    }

    private void store(CommandSender sender, String name) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c손에 든 아이템을 넣는 명령어라서 유저만 쓸 수 있습니다.");
            return;
        }
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item.getType().isAir()) {
            sender.sendMessage("§c넣을 아이템을 손에 들어 주세요.");
            return;
        }
        OfflinePlayer target = find(name);
        if (target == null) {
            sender.sendMessage("§c서버에 접속한 적이 없는 유저입니다: " + name);
            return;
        }
        service.storeItems(target.getUniqueId(), List.of(item), "관리자");
        sender.sendMessage("§a손에 든 아이템을 복사해 " + target.getName() + "의 보관함에 넣었습니다.");
    }

    /** 이름으로 외부 서버에 물어보면 멈출 수 있어, 접속한 적이 있는 유저에서만 찾는다. */
    private static OfflinePlayer find(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online;
        for (OfflinePlayer player : Bukkit.getOfflinePlayers()) {
            if (name.equalsIgnoreCase(player.getName())) return player;
        }
        return null;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        String first = args[0];
        return switch (args.length) {
            case 1 -> match(first, List.of("보상", "조건", "출처", "보관", "전투"));
            case 2 -> match(args[1], Bukkit.getOnlinePlayers().stream().map(Player::getName).toList());
            case 3 -> switch (first) {
                case "보상" -> match(args[2], rewards.keySet());
                case "조건" -> match(args[2], conditions.keySet());
                case "출처" -> match(args[2], List.of("지우기"));
                default -> List.of();
            };
            default -> List.of();
        };
    }

    private static List<String> match(String typed, Collection<String> options) {
        return options.stream().filter(option -> option.startsWith(typed)).toList();
    }
}
