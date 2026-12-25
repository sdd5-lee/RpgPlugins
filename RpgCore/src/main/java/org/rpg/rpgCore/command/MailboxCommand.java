package org.rpg.rpgCore.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.core.CoreService;
import org.rpg.rpgCore.menu.MailboxMenu;

import java.util.List;

/** /보관함 */
public final class MailboxCommand implements TabExecutor {

    private final Plugin plugin;
    private final CoreService service;

    public MailboxCommand(Plugin plugin, CoreService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c유저만 쓸 수 있는 명령어입니다.");
        } else if (service.mailbox(player).isEmpty()) {
            player.sendMessage("§e[보관함] §f비어 있습니다.");
        } else {
            new MailboxMenu(plugin, service).open(player);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
