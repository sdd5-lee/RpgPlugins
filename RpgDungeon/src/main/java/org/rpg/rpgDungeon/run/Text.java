package org.rpg.rpgDungeon.run;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.entity.Player;

/** 유저에게 보이는 글. */
public final class Text {

    public static final String PREFIX = "§5[던전] §f";
    private static final int SECOND = 20;

    private Text() {
    }

    public static void actionBar(Player player, String text) {
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacy(text));
    }

    /** 틱을 초로. 1틱이라도 남았으면 1초다. */
    public static int seconds(int ticks) {
        return (ticks + SECOND - 1) / SECOND;
    }

    /** 예: "4분 12초" */
    public static String time(int ticks) {
        int seconds = seconds(ticks);
        if (seconds < 60) return seconds + "초";
        return seconds / 60 + "분" + (seconds % 60 == 0 ? "" : " " + seconds % 60 + "초");
    }
}
