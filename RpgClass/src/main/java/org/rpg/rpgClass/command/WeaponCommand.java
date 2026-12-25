package org.rpg.rpgClass.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgClass.core.ClassService;

import java.util.List;

/** /직업무기 */
public record WeaponCommand(ClassService service) implements TabExecutor {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c유저만 쓸 수 있는 명령어입니다.");
            return true;
        }
        String problem = service.giveWeapons(player);
        if (problem != null) service.core().sendNotice(player, "§c[직업] " + problem);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
