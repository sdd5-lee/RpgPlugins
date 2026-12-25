package org.rpg.rpgCore.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.guide.AdminGuide;
import org.rpg.rpgCore.guide.EntryMenu;
import org.rpg.rpgCore.guide.GroupMenu;

import java.util.List;

/** /관리자 [찾을 말] */
public record AdminCommand(Plugin plugin, AdminGuide guide) implements TabExecutor {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c창을 여는 명령어라서 유저만 쓸 수 있습니다.");
        } else if (args.length == 0) {
            new GroupMenu(plugin, guide).open(player);
        } else {
            String text = String.join(" ", args);
            if (guide.search(player, text).isEmpty()) player.sendMessage("§c[관리자] 찾는 명령어가 없습니다: " + text);
            else new EntryMenu(plugin, "명령어 찾기: " + text, who -> guide.search(who, text), () -> new GroupMenu(plugin, guide).open(player)).open(player);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
