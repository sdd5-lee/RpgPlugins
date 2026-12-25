package org.farmPlugin.teamPlugin;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.farmPlugin.teamPlugin.api.PartyView;

import java.util.UUID;

public final class PartyMessages {

    private static final String PREFIX = "§b[파티] §f";
    private static final String ERROR_PREFIX = "§c[파티] ";

    private PartyMessages() {
    }

    public static void info(CommandSender target, String text) {
        target.sendMessage(PREFIX + text);
    }

    public static void error(CommandSender target, String text) {
        target.sendMessage(ERROR_PREFIX + text);
    }

    /** 접속 중일 때만 보낸다. */
    public static void info(UUID target, String text) {
        Player player = Bukkit.getPlayer(target);
        if (player != null) info(player, text);
    }

    public static void broadcast(PartyView party, String text) {
        for (UUID member : party.members()) info(member, text);
    }

    /** 뒤에 [수락] [거절]을 붙인다. 클릭하면 상대 이름으로 명령어를 쓴다. */
    public static void ask(Player target, String text, String otherName) {
        BaseComponent[] message = new ComponentBuilder("[파티] ").color(ChatColor.AQUA)
                .append(text + " ").color(ChatColor.WHITE)
                .append("[수락]").color(ChatColor.GREEN).event(run("/파티 수락 " + otherName))
                .append(" ", ComponentBuilder.FormatRetention.NONE)
                .append("[거절]").color(ChatColor.RED).event(run("/파티 거절 " + otherName))
                .create();
        target.spigot().sendMessage(message);
    }

    private static ClickEvent run(String command) {
        return new ClickEvent(ClickEvent.Action.RUN_COMMAND, command);
    }

    /** 60초 단위로 떨어지면 분으로 쓴다. */
    public static String duration(long millis) {
        long seconds = millis / 1000;
        return seconds >= 60 && seconds % 60 == 0 ? seconds / 60 + "분" : seconds + "초";
    }
}
