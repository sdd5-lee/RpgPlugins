package org.rpg.rpgStat.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.core.StatService;
import org.rpg.rpgStat.gui.StatGui;

import java.util.List;

/** /스탯, /스탯 찍기 */
public final class StatCommand implements TabExecutor {

    private final StatService service;
    private final StatGui gui;

    public StatCommand(StatService service, StatGui gui) {
        this.service = service;
        this.gui = gui;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c게임 안에서만 쓸 수 있습니다.");
            return true;
        }
        if (args.length == 0) {
            gui.openStats(player);
            return true;
        }
        if (args.length != 3 || !args[0].equals("찍기")) {
            player.sendMessage("§e/스탯 §7- 스탯 창 열기");
            player.sendMessage("§e/스탯 찍기 <힘|민첩|체력|행운|인내> <개수>");
            return true;
        }
        GeneralStat stat = GeneralStat.find(args[1]);
        Integer amount = CommandUtil.positive(args[2]);
        if (stat == null || amount == null) {
            player.sendMessage("§c스탯 이름과 1 이상의 개수를 적어 주세요.");
            return true;
        }
        if (service.addPoints(player, stat, amount)) {
            player.sendMessage("§a[스탯] §f" + stat.displayName() + " +" + amount + " (남은 포인트 " + service.getAvailablePoints(player) + ")");
        } else {
            player.sendMessage("§c[스탯] 포인트가 부족합니다. 남은 포인트: " + service.getAvailablePoints(player));
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return switch (args.length) {
            case 1 -> CommandUtil.match(args[0], List.of("찍기"));
            case 2 -> CommandUtil.match(args[1], CommandUtil.GENERAL_STATS);
            default -> List.of();
        };
    }
}
