package org.rpg.rpgItem.gui;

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
    private static final long TIMEOUT = 60_000;

    private record Question(Consumer<String> onAnswer, Runnable onCancel, long until) {
    }

    private final Plugin plugin;
    /** 채팅 이벤트는 다른 스레드에서 온다. */
    private final Map<UUID, Question> waiting = new ConcurrentHashMap<>();

    public ChatPrompt(Plugin plugin) {
        this.plugin = plugin;
    }

    /** 답과 취소 모두 메인 스레드에서 알린다. */
    void ask(Player player, String question, Consumer<String> onAnswer, Runnable onCancel) {
        player.closeInventory();
        waiting.put(player.getUniqueId(), new Question(onAnswer, onCancel, System.currentTimeMillis() + TIMEOUT));
        player.sendMessage("§e[장비관리] " + question);
        player.sendMessage("§760초 안에 채팅으로 입력하세요. 그만두려면 §f" + CANCEL + "§7를 입력하세요.");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        Question question = waiting.remove(event.getPlayer().getUniqueId());
        if (question == null || System.currentTimeMillis() > question.until()) return;
        event.setCancelled(true);
        String answer = event.getMessage().strip();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!event.getPlayer().isOnline()) return;
            if (answer.equals(CANCEL)) question.onCancel().run();
            else question.onAnswer().accept(answer);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        waiting.remove(event.getPlayer().getUniqueId());
    }
}
