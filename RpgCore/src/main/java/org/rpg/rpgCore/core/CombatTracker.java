package org.rpg.rpgCore.core;

import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** 마지막으로 때리거나 맞은 때를 기억한다. 다시 접속해도 남은 시간은 그대로다. */
public final class CombatTracker implements Listener {

    private long duration;
    private final Map<UUID, Long> lastFight = new HashMap<>();

    /** 마지막으로 때리거나 맞은 뒤 전투 중으로 보는 시간. */
    public void setSeconds(int seconds) {
        this.duration = TimeUnit.SECONDS.toNanos(seconds);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof LivingEntity victim) || victim instanceof ArmorStand) return;
        // 화살과 물약도 쏜 유저로 찾는다
        if (!(event.getDamageSource().getCausingEntity() instanceof LivingEntity attacker) || attacker.equals(victim)) return;
        if (attacker instanceof Player player) enter(player);
        if (victim instanceof Player player) enter(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        lastFight.remove(event.getEntity().getUniqueId());
    }

    private void enter(Player player) {
        long now = System.nanoTime();
        lastFight.values().removeIf(time -> now - time >= duration);
        lastFight.put(player.getUniqueId(), now);
    }

    int secondsLeft(Player player) {
        Long last = lastFight.get(player.getUniqueId());
        if (last == null) return 0;
        long left = duration - (System.nanoTime() - last);
        return left <= 0 ? 0 : (int) Math.ceil(left / 1e9);
    }
}
