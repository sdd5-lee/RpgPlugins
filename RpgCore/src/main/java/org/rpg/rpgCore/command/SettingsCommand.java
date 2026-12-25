package org.rpg.rpgCore.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.core.CoreService;
import org.rpg.rpgCore.settings.HubMenu;
import org.rpg.rpgCore.settings.SettingsPage;

import java.util.List;
import java.util.Locale;

/** /서버설정 */
public record SettingsCommand(Plugin plugin, CoreService service) implements TabExecutor {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) sender.sendMessage("§c창을 여는 명령어라서 유저만 쓸 수 있습니다.");
        else if (args.length == 0) new HubMenu(plugin, service::settingsPages).open(player);
        else service.openSettings(player, args[0]);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length != 1) return List.of();
        String typed = args[0].toLowerCase(Locale.ROOT);
        return service.settingsPages().stream().filter(page -> sender.hasPermission(page.permission()))
                .map(SettingsPage::id).filter(id -> id.toLowerCase(Locale.ROOT).startsWith(typed)).toList();
    }
}
