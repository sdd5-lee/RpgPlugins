package org.rpg.rpgClass.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgClass.core.ClassService;
import org.rpg.rpgClass.gui.ClassMenu;

import java.util.List;

/** /직업 */
public final class ClassCommand implements TabExecutor {

    private final Plugin plugin;
    private final ClassService service;

    public ClassCommand(Plugin plugin, ClassService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player player) ClassMenu.openFor(plugin, service, player);
        else sender.sendMessage("§c유저만 쓸 수 있는 명령어입니다.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
