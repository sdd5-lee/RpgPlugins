package org.rpg.rpgSkill.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgSkill.cast.TimedEffects;
import org.rpg.rpgSkill.hotbar.HotbarListener;
import org.rpg.rpgSkill.player.SkillService;

import java.util.function.Consumer;
import java.util.logging.Level;

/** 접속, 퇴장, 죽음에 맞춰 스킬 상태를 만들고 지운다. */
public final class PlayerListener implements Listener {

    private final Plugin plugin;
    private final SkillService service;
    private final HotbarListener hotbar;
    private final TimedEffects effects;
    private final CombatListener combat;
    private final Consumer<Player> onQuit;

    public PlayerListener(Plugin plugin, SkillService service, HotbarListener hotbar, TimedEffects effects, CombatListener combat, Consumer<Player> onQuit) {
        this.plugin = plugin;
        this.service = service;
        this.hotbar = hotbar;
        this.effects = effects;
        this.combat = combat;
        this.onQuit = onQuit;
    }

    // RpgStat과 RpgCore가 유저 정보를 만든 뒤에 처리한다
    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent event) {
        join(event.getPlayer());
    }

    public void join(Player player) {
        hotbar.removeIcons(player);
        try {
            service.join(player);
        } catch (IllegalStateException e) {
            // RpgCore가 데이터를 읽지 못해 곧 내보낼 유저다
            plugin.getLogger().log(Level.WARNING, "스킬을 불러오지 못했습니다: " + player.getUniqueId(), e);
        }
    }

    // RpgCore와 RpgStat이 MONITOR에서 저장하기 전에 정리한다
    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        quit(event.getPlayer());
    }

    public void quit(Player player) {
        effects.clear(player);
        combat.forget(player);
        onQuit.accept(player);
        service.quit(player);
        hotbar.removeIcons(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        service.endCasts(event.getEntity());
        effects.clear(event.getEntity());
    }
}
