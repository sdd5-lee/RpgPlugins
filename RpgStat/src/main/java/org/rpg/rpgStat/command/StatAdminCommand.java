package org.rpg.rpgStat.command;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.core.LevelRules;
import org.rpg.rpgStat.core.StatService;
import org.rpg.rpgStat.gui.StatGui;
import org.rpg.rpgStat.gui.StatItems;
import org.rpg.rpgStat.player.PlayerData;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** /스탯관리. 접속 중인 유저만 바꿀 수 있다. */
public final class StatAdminCommand implements TabExecutor {

    private static final int MAX_AMOUNT = 100_000;
    private static final String SETTINGS = "설정";
    private static final List<String> ACTIONS = List.of(SETTINGS, "정보", "회복", "레벨", "초월", "포인트", "찍기", "되돌리기", "초기화", "아이템", "지급", "출처");

    private final StatService service;
    private final StatItems items;

    public StatAdminCommand(StatService service, StatItems items) {
        this.service = service;
        this.items = items;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equals(SETTINGS)) {
            // RpgStat은 RpgCore 없이도 켜지므로, 창은 RpgCore의 명령어로 연다
            if (!(sender instanceof Player player)) sender.sendMessage("§c게임 안에서만 쓸 수 있습니다.");
            else if (Bukkit.getPluginCommand("서버설정") == null) sender.sendMessage("§cRpgCore가 있어야 설정 창을 열 수 있습니다.");
            else player.performCommand("서버설정 RpgStat");
            return true;
        }
        if (args.length < 2) {
            sendHelp(sender);
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null || !service.hasOwnStats(target)) {
            sender.sendMessage("§c접속 중인 유저가 아닙니다: " + args[1]);
            return true;
        }
        switch (args[0]) {
            case "정보" -> sendInfo(sender, target);
            case "회복" -> heal(sender, target, args);
            case "레벨" -> setLevel(sender, target, args);
            case "초월" -> ascend(sender, target);
            case "포인트" -> addBonus(sender, target, args);
            case "찍기" -> changePoints(sender, target, args, true);
            case "되돌리기" -> changePoints(sender, target, args, false);
            case "초기화" -> sender.sendMessage("§a" + target.getName() + "의 " + service.resetPoints(target) + "포인트를 모두 되돌렸습니다.");
            case "아이템" -> giveItem(sender, target, args);
            case "지급" -> grant(sender, target, args);
            case "출처" -> listGrants(sender, target);
            default -> sendHelp(sender);
        }
        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage("§e/스탯관리 설정 §7- 레벨, 기본 스탯, 피해 공식, 버프를 고칩니다.");
        sender.sendMessage("§e/스탯관리 정보 <유저>");
        sender.sendMessage("§e/스탯관리 회복 <유저> [퍼센트] §7- 체력을 채웁니다. 적지 않으면 모두 채웁니다.");
        sender.sendMessage("§e/스탯관리 레벨 <유저> <1~" + service.settings().levels.maxLevel() + ">");
        sender.sendMessage("§e/스탯관리 초월 <유저> §7- 최고 레벨 유저를 초월시키고 포인트를 줍니다.");
        sender.sendMessage("§e/스탯관리 포인트 <유저> <개수> §7- 쓸 수 있는 포인트를 더합니다. 음수면 뺍니다.");
        sender.sendMessage("§e/스탯관리 찍기 <유저> <스탯> <개수> §7- 유저의 남은 포인트로 찍습니다.");
        sender.sendMessage("§e/스탯관리 되돌리기 <유저> <스탯> <개수>");
        sender.sendMessage("§e/스탯관리 초기화 <유저>");
        sender.sendMessage("§e/스탯관리 아이템 <유저> <초기화권|조절권> [개수]");
        sender.sendMessage("§e/스탯관리 지급 <유저> <출처> <개수> §7- 같은 출처는 한 번만 줍니다.");
        sender.sendMessage("§e/스탯관리 출처 <유저> §7- 포인트를 받은 출처를 봅니다.");
    }

    private void sendInfo(CommandSender sender, Player target) {
        PlayerData data = service.data(target);
        sender.sendMessage("§e" + target.getName() + " §f레벨 " + data.level() + ", 남은 포인트 " + service.getAvailablePoints(target)
                + ", 추가 포인트 " + data.bonusPoints());
        for (GeneralStat stat : GeneralStat.values()) sender.sendMessage("§7" + stat.displayName() + ": §f" + data.points(stat));
        StatGui.detailLines(service.getStats(target)).forEach(sender::sendMessage);
    }

    /** NPC와 명령어블럭이 자주 쓰므로 콘솔에는 알리지 않는다. */
    private void heal(CommandSender sender, Player target, String[] args) {
        Integer percent = args.length >= 3 ? CommandUtil.positive(args[2]) : Integer.valueOf(100);
        if (percent == null || percent > 100) {
            sender.sendMessage("§c채울 체력을 1부터 100까지의 퍼센트로 적어 주세요.");
            return;
        }
        double healed = service.heal(target, service.maxHealth(target) * percent / 100);
        target.sendMessage(healed > 0 ? "§a체력을 회복했습니다." : "§7회복할 체력이 없습니다.");
        if (sender instanceof Player && !sender.equals(target)) sender.sendMessage("§a" + target.getName() + "의 체력을 " + Math.round(healed) + " 채웠습니다.");
    }

    private void setLevel(CommandSender sender, Player target, String[] args) {
        Integer level = args.length == 3 ? CommandUtil.positive(args[2]) : null;
        LevelRules rules = service.settings().levels;
        if (level == null || level > rules.maxLevel()) {
            sender.sendMessage("§c레벨은 1부터 " + rules.maxLevel() + "까지입니다. " + rules.ascendedLevel() + "레벨은 /스탯관리 초월 을 써 주세요.");
            return;
        }
        service.setLevel(target, level);
        sender.sendMessage("§a" + target.getName() + "의 레벨을 " + level + "(으)로 바꿨습니다.");
    }

    private void ascend(CommandSender sender, Player target) {
        LevelRules rules = service.settings().levels;
        if (!service.ascend(target)) {
            sender.sendMessage("§c" + rules.maxLevel() + "레벨 유저만 초월할 수 있습니다. 지금 레벨: " + service.getLevel(target));
            return;
        }
        target.sendMessage("§6[스탯] §f" + rules.ascendedLevel() + "레벨로 초월해 " + rules.ascendPoints() + "포인트를 받았습니다!");
        sender.sendMessage("§a" + target.getName() + "을(를) " + rules.ascendedLevel() + "레벨로 초월시켰습니다.");
    }

    private void addBonus(CommandSender sender, Player target, String[] args) {
        Integer amount = args.length == 3 ? CommandUtil.integer(args[2]) : null;
        if (amount == null || amount == 0 || amount < -MAX_AMOUNT || amount > MAX_AMOUNT) {
            sender.sendMessage("§c더하거나 뺄 개수를 적어 주세요. 예: 5 또는 -5");
            return;
        }
        service.addBonusPoints(target, amount);
        sender.sendMessage("§a" + target.getName() + "의 추가 포인트가 " + service.data(target).bonusPoints() + "이(가) 되었습니다.");
    }

    private void changePoints(CommandSender sender, Player target, String[] args, boolean add) {
        GeneralStat stat = args.length == 4 ? GeneralStat.find(args[2]) : null;
        Integer amount = args.length == 4 ? CommandUtil.positive(args[3]) : null;
        if (stat == null || amount == null) {
            sender.sendMessage("§c스탯 이름과 1 이상의 개수를 적어 주세요.");
            return;
        }
        if (!add) {
            sender.sendMessage("§a" + target.getName() + "의 " + stat.displayName() + "에서 "
                    + service.refundPoints(target, stat, amount) + "포인트를 되돌렸습니다.");
        } else if (service.addPoints(target, stat, amount)) {
            sender.sendMessage("§a" + target.getName() + "의 " + stat.displayName() + "에 " + amount + "포인트를 찍었습니다.");
        } else {
            sender.sendMessage(StatGui.refusal(service, target, stat, amount));
        }
    }

    private void grant(CommandSender sender, Player target, String[] args) {
        Integer amount = args.length == 4 ? CommandUtil.positive(args[3]) : null;
        if (amount == null || amount > MAX_AMOUNT) {
            sender.sendMessage("§c출처와 1 이상의 개수를 적어 주세요. 예: /스탯관리 지급 " + target.getName() + " test:1 5");
            return;
        }
        if (service.grantPoints(target, args[2], amount)) {
            sender.sendMessage("§a" + target.getName() + "에게 " + args[2] + " 출처로 " + amount + "포인트를 줬습니다.");
        } else {
            sender.sendMessage("§c" + target.getName() + "은(는) " + args[2] + "에서 이미 포인트를 받았습니다.");
        }
    }

    private void listGrants(CommandSender sender, Player target) {
        Map<String, Integer> grants = service.data(target).grants();
        sender.sendMessage("§e" + target.getName() + "§f이(가) 포인트를 받은 출처: " + (grants.isEmpty() ? "없음" : grants.size() + "곳"));
        grants.forEach((source, amount) -> sender.sendMessage("§7" + source + ": §f" + amount));
    }

    private void giveItem(CommandSender sender, Player target, String[] args) {
        StatItems.Type type = args.length >= 3 ? StatItems.Type.find(args[2]) : null;
        Integer amount = args.length >= 4 ? CommandUtil.positive(args[3]) : Integer.valueOf(1);
        if (type == null || amount == null || amount > 2304) {
            sender.sendMessage("§c초기화권이나 조절권, 그리고 1~2304개를 적어 주세요.");
            return;
        }
        items.give(target, type, amount);
        sender.sendMessage("§a" + target.getName() + "에게 " + type.commandName() + " " + amount + "장을 줬습니다.");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return switch (args.length) {
            case 1 -> CommandUtil.match(args[0], ACTIONS);
            case 2 -> CommandUtil.match(args[1], CommandUtil.playerNames());
            case 3 -> switch (args[0]) {
                case "찍기", "되돌리기" -> CommandUtil.match(args[2], CommandUtil.GENERAL_STATS);
                case "아이템" -> CommandUtil.match(args[2], Arrays.stream(StatItems.Type.values()).map(StatItems.Type::commandName).toList());
                default -> List.of();
            };
            default -> List.of();
        };
    }
}
