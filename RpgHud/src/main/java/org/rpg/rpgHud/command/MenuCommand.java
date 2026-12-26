package org.rpg.rpgHud.command;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.function.Consumer;

/** /메뉴: 편의 메뉴를 연다. */
public final class MenuCommand implements TabExecutor {

    private final Consumer<Player> open;

    public MenuCommand(Consumer<Player> open) {
        this.open = open;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player player) open.accept(player);
        else sender.sendMessage("§c게임 안에서만 쓸 수 있습니다.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        return List.of();
    }
}
