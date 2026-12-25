package org.rpg.rpgSkill.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgSkill.gui.SkillHomeMenu;
import org.rpg.rpgSkill.player.SkillService;

import java.util.List;

/** /스킬 */
public final class SkillCommand implements TabExecutor {

    private final Plugin plugin;
    private final SkillService service;

    public SkillCommand(Plugin plugin, SkillService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) sender.sendMessage("§c유저만 쓸 수 있는 명령어입니다.");
        else if (!service.isLoaded(player)) player.sendMessage("§c[스킬] 아직 불러오는 중입니다. 잠시 후 다시 해 주세요.");
        else new SkillHomeMenu(plugin, service).open(player);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
