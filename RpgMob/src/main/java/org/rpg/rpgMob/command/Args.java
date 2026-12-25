package org.rpg.rpgMob.command;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.List;

/** 명령어의 값을 읽는다. 잘못되면 IllegalArgumentException. */
final class Args {

    private Args() {
    }

    static List<String> match(String typed, Collection<String> candidates) {
        return candidates.stream().filter(text -> text.startsWith(typed)).toList();
    }

    static int whole(String text, int min, int max) {
        return (int) number(text, min, max);
    }

    static long number(String text, long min, long max) {
        long value;
        try {
            value = Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("숫자가 아닙니다: " + text);
        }
        if (value < min || value > max) throw new IllegalArgumentException(min + "부터 " + max + "까지 쓸 수 있습니다: " + text);
        return value;
    }

    static double decimal(String text, double min, double max) {
        double value;
        try {
            value = Double.parseDouble(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("숫자가 아닙니다: " + text);
        }
        if (!(value >= min && value <= max)) throw new IllegalArgumentException(min + "부터 " + max + "까지 쓸 수 있습니다: " + text);
        return value;
    }

    static Player self(CommandSender sender) {
        if (sender instanceof Player player) return player;
        throw new IllegalArgumentException("게임 안에서만 쓸 수 있습니다.");
    }

    static Player online(String name) {
        Player player = Bukkit.getPlayerExact(name);
        if (player == null) throw new IllegalArgumentException("접속하지 않은 유저입니다: " + name);
        return player;
    }

    /** 12.0은 12로, 12.5는 12.5로 쓴다. */
    static String format(double value) {
        double rounded = Math.round(value * 10) / 10.0;
        return rounded == Math.rint(rounded) ? String.format("%,d", (long) rounded) : String.format("%,.1f", rounded);
    }
}
