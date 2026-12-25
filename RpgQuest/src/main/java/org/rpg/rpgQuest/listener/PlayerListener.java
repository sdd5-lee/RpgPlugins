package org.rpg.rpgQuest.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.rpg.rpgQuest.RpgQuest;
import org.rpg.rpgQuest.content.RpgWorld;

import java.util.logging.Level;

/** 접속과 퇴장, 열지 않은 세계로 들어가는 것 막기. */
public final class PlayerListener implements Listener {

    private final RpgQuest plugin;

    public PlayerListener(RpgQuest plugin) {
        this.plugin = plugin;
    }

    // RpgStat과 RpgCore(LOWEST)가 데이터를 불러온 뒤, 다른 모듈(NORMAL부터)이 여기서 등록한 조건을 쓰기 전에 처리한다
    @EventHandler(priority = EventPriority.LOW)
    public void onJoin(PlayerJoinEvent event) {
        join(event.getPlayer());
    }

    public void join(Player player) {
        try {
            plugin.players().join(player);
        } catch (IllegalStateException e) {
            // RpgCore가 데이터를 읽지 못해 곧 내보낼 유저다
            plugin.getLogger().log(Level.WARNING, "진행 상황을 불러오지 못했습니다: " + player.getUniqueId(), e);
            return;
        }
        plugin.quests().join(player);
        plugin.codex().giveRewards(player);
        plugin.story().join(player);
        plugin.portals().join(player);
    }

    // RpgStat과 RpgCore가 MONITOR에서 저장하기 전에 정리한다
    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        quit(event.getPlayer());
    }

    public void quit(Player player) {
        if (!plugin.players().isLoaded(player)) return;
        plugin.talks().quit(player);
        plugin.sight().quit(player);
        plugin.portals().quit(player);
        plugin.story().quit(player);
        plugin.quests().quit(player);
        plugin.players().quit(player);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getTo() == null) return;
        RpgWorld to = plugin.content().worldAt(event.getTo());
        if (to == null || to.equals(plugin.content().worldAt(event.getFrom())) || plugin.story().canEnter(event.getPlayer(), to)) return;
        event.setCancelled(true);
        plugin.core().sendNotice(event.getPlayer(), "§c[세계] " + to.name() + "은(는) 아직 열리지 않아서 갈 수 없습니다.");
    }
}
