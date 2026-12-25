package org.rpg.rpgQuest.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgQuest.RpgQuest;
import org.rpg.rpgQuest.gui.CodexMenu;

import java.util.List;

/** /신화도감 */
public final class CodexCommand implements TabExecutor {

    private final RpgQuest plugin;

    public CodexCommand(RpgQuest plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player player && plugin.players().isLoaded(player)) new CodexMenu(plugin).open(player);
        else sender.sendMessage("§c[도감] 접속 중인 유저만 쓸 수 있습니다.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return List.of();
    }
}
