package org.rpg.rpgQuest.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgQuest.RpgQuest;
import org.rpg.rpgQuest.gui.QuestMenu;

import java.util.List;

/** /퀘스트. "선택"은 대화의 버튼을 눌렀을 때 쓴다. */
public final class QuestCommand implements TabExecutor {

    private final RpgQuest plugin;

    public QuestCommand(RpgQuest plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player) || !plugin.players().isLoaded(player)) {
            sender.sendMessage("§c[퀘스트] 접속 중인 유저만 쓸 수 있습니다.");
            return true;
        }
        if (args.length != 3 || !args[0].equals("선택")) {
            new QuestMenu(plugin).open(player);
            return true;
        }
        try {
            plugin.dialogs().choose(player, Integer.parseInt(args[1]), Integer.parseInt(args[2]));
        } catch (NumberFormatException e) {
            new QuestMenu(plugin).open(player);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return List.of();
    }
}
