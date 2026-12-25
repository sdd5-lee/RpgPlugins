package org.rpg.rpgStat.listener;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.rpg.rpgStat.api.BuffView;
import org.rpg.rpgStat.core.StatService;

import java.util.Locale;

/** 보스전 디버프의 이동 금지와 물약 제한. */
public final class BossRuleListener implements Listener {

    private static final String NO_TRAVEL = "§c[보스전] 지금은 이동할 수 없습니다.";

    private final StatService service;

    public BossRuleListener(StatService service) {
        this.service = service;
    }

    /** 던지기 전에 막아서 아이템이 사라지지 않게 한다. */
    // 허공 클릭은 처음부터 취소된 상태로 들어오므로 ignoreCancelled 대신 아이템 사용이 막혔는지를 본다
    @EventHandler(priority = EventPriority.LOW)
    public void onUse(PlayerInteractEvent event) {
        if (event.getItem() == null || event.useItemInHand() == Event.Result.DENY) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Player player = event.getPlayer();
        switch (event.getItem().getType()) {
            case ENDER_PEARL -> {
                if (service.canTravel(player)) return;
                event.setUseItemInHand(Event.Result.DENY);
                player.sendMessage(NO_TRAVEL);
            }
            case SPLASH_POTION, LINGERING_POTION -> {
                if (refusePotion(player)) event.setUseItemInHand(Event.Result.DENY);
            }
            default -> { }
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        Player player = event.getPlayer();
        if (event.getItem().getType() == Material.CHORUS_FRUIT && !service.canTravel(player)) {
            event.setCancelled(true);
            player.sendMessage(NO_TRAVEL);
        } else if (event.getItem().getType() == Material.POTION && refusePotion(player)) {
            event.setCancelled(true);
        }
    }

    private boolean refusePotion(Player player) {
        BuffView block = service.potionBlock(player);
        if (block == null) return false;
        player.sendMessage("§c[보스전] 물약을 더 쓸 수 없습니다. (" + block.potionsUsed() + "/" + block.potionLimit() + ")");
        return true;
    }

    // 다른 플러그인이 막은 물약은 세지 않는다
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotionDrunk(PlayerItemConsumeEvent event) {
        if (event.getItem().getType() == Material.POTION) service.countPotion(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPotionThrown(ProjectileLaunchEvent event) {
        if (event.getEntity() instanceof ThrownPotion potion && potion.getShooter() instanceof Player player) service.countPotion(player);
    }

    /** 디버프가 걸리기 전에 던진 엔더 진주도 막는다. 던전이 유저를 옮기는 것은 막지 않는다. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        switch (event.getCause()) {
            case ENDER_PEARL, CHORUS_FRUIT -> {
                if (service.canTravel(event.getPlayer())) return;
                event.setCancelled(true);
                event.getPlayer().sendMessage(NO_TRAVEL);
            }
            default -> { }
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent event) {
        if (!event.isGliding() || !(event.getEntity() instanceof Player player) || service.canTravel(player)) return;
        event.setCancelled(true);
        player.sendMessage(NO_TRAVEL);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (service.canTravel(player) || player.hasPermission("rpgstat.admin")) return;
        String name = event.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        name = name.substring(name.indexOf(':') + 1); // "essentials:home"처럼 써도 막는다
        if (!service.settings().travelCommands.contains(name)) return;
        event.setCancelled(true);
        player.sendMessage(NO_TRAVEL);
    }
}
