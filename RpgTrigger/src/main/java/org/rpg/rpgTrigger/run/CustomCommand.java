package org.rpg.rpgTrigger.run;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.rpg.rpgTrigger.content.Triggers.CommandTrigger;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** 트리거로 만든 모든 명령어를 받는다. */
public final class CustomCommand implements TabExecutor {

    private final Supplier<Map<String, CommandTrigger>> commands;
    private final TriggerRunner runner;

    public CustomCommand(Supplier<Map<String, CommandTrigger>> commands, TriggerRunner runner) {
        this.commands = commands;
        this.runner = runner;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        CommandTrigger found = commands.get().get(command.getName());
        if (found == null) return true;
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c게임 안에서만 쓸 수 있습니다. 콘솔에서는 /트리거 실행 명령어 " + found.trigger().id() + " <유저>를 씁니다.");
            return true;
        }
        int needed = found.trigger().needed();
        if (args.length < needed) player.sendMessage("§c사용법: " + (found.usage().isEmpty() ? usage(command.getName(), needed) : found.usage()));
        else runner.start(player, found.trigger(), List.of(args));
        return true;
    }

    private static String usage(String name, int needed) {
        StringBuilder text = new StringBuilder("/" + name);
        for (int i = 1; i <= needed; i++) text.append(" <값").append(needed == 1 ? "" : i).append('>');
        return text.toString();
    }

    /** 값이 필요한 명령어에서는 유저의 이름을 보여 준다. */
    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        CommandTrigger found = commands.get().get(command.getName());
        return found != null && args.length <= found.trigger().needed() ? null : List.of();
    }
}
