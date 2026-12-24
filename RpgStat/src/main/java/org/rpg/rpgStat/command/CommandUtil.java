package org.rpg.rpgStat.command;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.rpg.rpgStat.api.GeneralStat;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;

final class CommandUtil {

    static final List<String> GENERAL_STATS = Arrays.stream(GeneralStat.values()).map(GeneralStat::displayName).toList();

    private CommandUtil() {
    }

    /** 숫자가 아니면 null. */
    static Integer integer(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** 1 이상의 정수가 아니면 null. */
    static Integer positive(String text) {
        Integer value = integer(text);
        return value != null && value > 0 ? value : null;
    }

    static List<String> match(String typed, Collection<String> options) {
        return options.stream().filter(option -> option.startsWith(typed)).toList();
    }

    static List<String> playerNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).map(String::valueOf).toList();
    }
}
