package org.rpg.rpgCore.menu;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** 창에서 글자를 입력받을 때, 창을 닫고 다음 채팅 한 줄을 받는다. 그 채팅은 다른 유저에게 보이지 않는다. */
public final class ChatPrompt implements Listener {

    private static final String CANCEL = "취소";
    private static final int DEFAULT_SECONDS = 60;
    private static final int SECOND = 20;

    private record Question(Plugin plugin, Consumer<String> onAnswer, Runnable onCancel) {
    }

    /** 채팅 이벤트는 다른 스레드에서 온다. */
    private static final Map<UUID, Question> WAITING = new ConcurrentHashMap<>();

    /** {@link #ask(Plugin, Player, String, int, Consumer, Runnable)}를 60초로 부른다. */
    public static void ask(Plugin plugin, Player player, String question, Consumer<String> onAnswer, Runnable onCancel) {
        ask(plugin, player, question, DEFAULT_SECONDS, onAnswer, onCancel);
    }

    /**
     * 답과 취소 모두 메인 스레드에서 알린다. 시간이 지나면 입력을 받지 않고, 아무것도 부르지 않는다.
     *
     * @param plugin 물어보는 플러그인. 그사이 꺼지면 답을 버린다
     */
    public static void ask(Plugin plugin, Player player, String question, int seconds, Consumer<String> onAnswer, Runnable onCancel) {
        player.closeInventory();
        Question asked = new Question(plugin, onAnswer, onCancel);
        WAITING.put(player.getUniqueId(), asked);
        player.sendMessage("§e[입력] §f" + question);
        player.sendMessage("§7" + seconds + "초 안에 채팅으로 입력하세요. 그만두려면 §f" + CANCEL + "§7를 입력하세요.");
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (WAITING.remove(player.getUniqueId(), asked)) player.sendMessage("§7[입력] 시간이 지나 그만두었습니다.");
        }, (long) seconds * SECOND);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Question question = WAITING.remove(event.getPlayer().getUniqueId());
        if (question == null || !question.plugin().isEnabled()) return;
        event.setCancelled(true);
        String answer = event.getMessage().strip();
        Bukkit.getScheduler().runTask(question.plugin(), () -> {
            if (!event.getPlayer().isOnline()) return;
            if (answer.equals(CANCEL)) question.onCancel().run();
            else question.onAnswer().accept(answer);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        WAITING.remove(event.getPlayer().getUniqueId());
    }
}
