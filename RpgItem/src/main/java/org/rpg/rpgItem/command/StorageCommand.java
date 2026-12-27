package org.rpg.rpgItem.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgItem.gui.Menus;

import java.util.List;

/** /장비보관함. 관리자가 모든 장비를 보고 꺼낸다. */
public record StorageCommand(Menus menus) implements TabExecutor {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player player) menus.equipmentStorage(player, String.join(" ", args));
        else sender.sendMessage("§c게임 안에서만 쓸 수 있습니다. 콘솔에서는 /장비관리 지급 을 쓰세요.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
