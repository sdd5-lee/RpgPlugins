package org.rpg.rpgItem.content;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 장비가 실행하는 명령어의 문구. 쓰는 순간의 값으로 자리 표시를 채운다. */
public final class CommandText {

    public static final String TARGET = "{target}";
    public static final List<String> PLACEHOLDERS = List.of("{player}", "{uuid}", "{world}", "{x}", "{y}", "{z}", TARGET);
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{[a-z_]+}");

    private CommandText() {
    }

    /** 앞의 /를 떼고 확인한다. */
    public static String check(String text) {
        String command = text.strip();
        if (command.startsWith("/")) command = command.substring(1);
        if (command.isBlank()) throw new IllegalArgumentException("명령어가 비어 있습니다");
        Matcher matcher = PLACEHOLDER.matcher(command);
        while (matcher.find()) {
            if (!PLACEHOLDERS.contains(matcher.group())) {
                throw new IllegalArgumentException("명령어에 쓸 수 없는 자리 표시입니다: " + matcher.group() + " (" + String.join(" ", PLACEHOLDERS) + ")");
            }
        }
        return command;
    }

    /**
     * 대상이 접속한 유저가 아니면 이름 대신 UUID를 넣는다. 몬스터의 이름표나 NPC의 이름에는 띄어쓰기가 있어서 다른 명령어가 될 수 있다.
     *
     * @param target 없으면 null
     */
    public static String fill(String text, Player player, LivingEntity target) {
        Location at = player.getLocation();
        String filled = text.replace("{player}", player.getName())
                .replace("{uuid}", player.getUniqueId().toString())
                .replace("{world}", player.getWorld().getName())
                .replace("{x}", String.valueOf(at.getBlockX()))
                .replace("{y}", String.valueOf(at.getBlockY()))
                .replace("{z}", String.valueOf(at.getBlockZ()));
        if (target == null) return filled;
        return filled.replace(TARGET, Bukkit.getPlayer(target.getUniqueId()) != null ? target.getName() : target.getUniqueId().toString());
    }
}
