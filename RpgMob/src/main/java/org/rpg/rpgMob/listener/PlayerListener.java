package org.rpg.rpgMob.listener;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.rpg.rpgMob.content.Settings;
import org.rpg.rpgMob.ground.Grounds;
import org.rpg.rpgMob.ground.IdleTracker;
import org.rpg.rpgMob.reward.ExpService;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.function.Supplier;

/** 1초마다 유저의 사냥터, 자리 비움, 경험치 바를 새로 고친다. */
public final class PlayerListener implements Listener, Runnable {

    private final RpgStatApi stats;
    private final Supplier<Settings> settings;
    private final Grounds grounds;
    private final IdleTracker idle;
    private final ExpService exp;

    public PlayerListener(RpgStatApi stats, Supplier<Settings> settings, Grounds grounds, IdleTracker idle, ExpService exp) {
        this.stats = stats;
        this.settings = settings;
        this.grounds = grounds;
        this.idle = idle;
        this.exp = exp;
    }

    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            idle.check(player);
            int level = stats.getLevel(player);
            grounds.update(player, level);
            if (settings.get().expBar() && !isDrawnElsewhere()) showBar(player, level);
        }
    }

    /** RpgHud가 있으면 경험치를 거기서 그린다. */
    private static boolean isDrawnElsewhere() {
        return Bukkit.getPluginManager().isPluginEnabled("RpgHud");
    }

    /** 바닐라가 경험치를 다시 보내면 바뀌므로 매번 보낸다. 화면에만 보이고 바닐라 경험치는 그대로다. */
    private void showBar(Player player, int level) {
        try {
            player.sendExperienceChange(exp.progress(player), level);
        } catch (IllegalStateException e) {
            // RpgCore가 데이터를 읽지 못해 곧 내보낼 유저다. RpgCore가 이미 로그에 남겼다
        }
    }

    /** 경험치 바를 바닐라 값으로 되돌린다. */
    public void restoreBars() {
        if (!isDrawnElsewhere()) Bukkit.getOnlinePlayers().forEach(player -> player.sendExperienceChange(player.getExp(), player.getLevel()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        grounds.forget(event.getPlayer());
        idle.forget(event.getPlayer());
    }
}
