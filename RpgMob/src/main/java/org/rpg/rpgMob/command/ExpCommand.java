package org.rpg.rpgMob.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgMob.reward.ExpService;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.List;

/** /경험치. 자기 레벨과 경험치를 본다. */
public record ExpCommand(RpgStatApi stats, ExpService exp) implements TabExecutor {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c게임 안에서만 쓸 수 있습니다.");
            return true;
        }
        int level = stats.getLevel(player);
        long needed = exp.needed(player);
        if (needed == 0) {
            player.sendMessage("§e[경험치] §f" + level + "레벨 §7더 올릴 수 있는 경험치가 없습니다.");
            return true;
        }
        long now = exp.exp(player);
        player.sendMessage(String.format("§e[경험치] §f%d레벨 §7· §f%,d §7/ %,d (%.1f%%) §7· 다음 레벨까지 §f%,d",
                level, now, needed, 100.0 * now / needed, needed - now));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
