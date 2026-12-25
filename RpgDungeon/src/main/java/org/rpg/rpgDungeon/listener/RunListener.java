package org.rpg.rpgDungeon.listener;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.farmPlugin.teamPlugin.api.PartyChangeEvent;
import org.rpg.rpgDungeon.run.Member;
import org.rpg.rpgDungeon.run.Run;
import org.rpg.rpgDungeon.run.Runs;

/** 던전에 들어가 있는 유저의 행동. */
public final class RunListener implements Listener {

    private final Plugin plugin;
    private final Runs runs;

    public RunListener(Plugin plugin, Runs runs) {
        this.plugin = plugin;
        this.runs = runs;
    }

    // ==========================================
    // 누르기
    // ==========================================

    // 허공 클릭은 처음부터 취소된 상태로 들어오므로 ignoreCancelled를 쓰지 않는다
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDownedUse(PlayerInteractEvent event) {
        if (isDowned(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDownedConsume(PlayerItemConsumeEvent event) {
        if (isDowned(event.getPlayer())) event.setCancelled(true);
    }

    private boolean isDowned(Player player) {
        Run run = runs.of(player);
        return run != null && run.member(player).state() == Member.State.DOWNED;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClickBlock(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND) return;
        Run run = runs.of(event.getPlayer());
        if (run != null && run.click(event.getPlayer(), event.getClickedBlock())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onClickEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Run run = runs.of(event.getPlayer());
        if (run != null && run.touch(event.getPlayer(), event.getRightClicked())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHitEntity(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        Run run = runs.of(player);
        if (run != null && run.touch(player, event.getEntity())) event.setCancelled(true);
    }

    // ==========================================
    // 움직이기
    // ==========================================

    /** 쓰러졌거나 붙잡힌 동안에는 둘러보기만 한다. 공중에 있었으면 떨어진다. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Run run = runs.of(event.getPlayer());
        if (run == null || run.member(event.getPlayer()).canMove()) return;
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getX() == to.getX() && from.getZ() == to.getZ() && to.getY() <= from.getY()) return;
        Location stay = to.clone();
        stay.setX(from.getX());
        stay.setY(Math.min(from.getY(), to.getY()));
        stay.setZ(from.getZ());
        event.setTo(stay);
    }

    /** 던전 월드는 따로 있어서, 다른 곳으로 옮겨지면 반드시 월드가 바뀐다. */
    @EventHandler
    public void onChangeWorld(PlayerChangedWorldEvent event) {
        runs.moved(event.getPlayer(), event.getPlayer().getLocation());
    }

    // ==========================================
    // 죽음
    // ==========================================

    /** 죽을 피해는 쓰러짐으로 바뀌므로 관리자가 죽인 것처럼 드문 때에만 불린다. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        if (runs.of(event.getEntity()) == null) return;
        event.setKeepInventory(true);
        event.setKeepLevel(true);
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    /** UtilityCore가 정한 부활 위치보다 나중에 정한다. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Run run = runs.of(player);
        if (run == null) return;
        event.setRespawnLocation(run.home());
        Bukkit.getScheduler().runTask(plugin, () -> runs.respawned(player));
    }

    // ==========================================
    // 접속과 파티
    // ==========================================

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        runs.joined(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onQuit(PlayerQuitEvent event) {
        runs.quit(event.getPlayer());
    }

    @EventHandler
    public void onPartyChange(PartyChangeEvent event) {
        runs.partyChanged(event);
    }
}
