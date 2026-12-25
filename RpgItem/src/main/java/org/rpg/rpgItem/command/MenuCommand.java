package org.rpg.rpgItem.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgItem.content.Forge;
import org.rpg.rpgItem.gui.Menus;

import java.util.List;

/** 유저가 쓰는 /제작, /분해, /룬. */
public record MenuCommand(Menus menus) implements TabExecutor {

    static final String FORGE_PERMISSION = "rpgitem.forge.";

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c게임 안에서만 쓸 수 있습니다. 콘솔에서는 /제작관리 열기 를 쓰세요.");
            return true;
        }
        switch (command.getName()) {
            case "분해" -> menus.dismantle(player);
            case "룬" -> menus.rune(player);
            default -> {
                Forge forge = args.length == 1 ? menus.content().get().forges().get(args[0]) : null;
                if (forge == null) player.sendMessage("§c[제작] /제작 <장소>");
                else if (!allowed(player, forge.name())) player.sendMessage("§c[제작] 그 대장간에 직접 가야 합니다.");
                else menus.forge(player, forge);
            }
        }
        return true;
    }

    private static boolean allowed(CommandSender sender, String forge) {
        return sender.hasPermission(FORGE_PERMISSION + forge) || sender.hasPermission("rpgitem.admin");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equals("제작") || args.length != 1) return List.of();
        return Completions.match(args[0], menus.content().get().forges().keySet().stream().filter(name -> allowed(sender, name)).toList());
    }
}
