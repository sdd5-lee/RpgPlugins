package org.rpg.rpgCore.api;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.entity.Player;

import java.util.function.BiConsumer;

/**
 * 화면 아래(액션바)에 잠깐 보여 주는 안내. 모든 모듈은 직접 보내지 않고 이것을 쓴다.
 * 액션바는 한 줄뿐이라, 체력바를 그리는 RpgHud가 켜져 있으면 거기에 맡겨서 체력바와 함께 보이게 한다.
 */
public final class ActionBar {

    private static final BiConsumer<Player, String> DIRECT =
            (player, text) -> player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacy(text));

    private static BiConsumer<Player, String> painter = DIRECT;

    private ActionBar() {
    }

    /** @param text §로 색을 넣은 글 */
    public static void send(Player player, String text) {
        painter.accept(player, text);
    }

    /** 앞으로 안내를 대신 그릴 곳. null이면 바로 보낸다. */
    public static void setPainter(BiConsumer<Player, String> next) {
        painter = next == null ? DIRECT : next;
    }
}
