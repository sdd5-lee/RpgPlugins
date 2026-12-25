package org.rpg.rpgDungeon.listener;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.Campfire;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.BlockInventoryHolder;

import java.util.Objects;
import java.util.UUID;

/** 던전 월드의 블록과 바닥의 아이템을 지킨다. 방은 다음 파티가 다시 쓴다. */
public final class WorldListener implements Listener {

    private final World world;

    public WorldListener(World world) {
        this.world = world;
    }

    private boolean isHere(Location location) {
        return world.equals(location.getWorld());
    }

    private void protect(Cancellable event, Location location, Player player) {
        boolean allowed = player != null && player.getGameMode() == GameMode.CREATIVE && player.hasPermission("rpgdungeon.admin");
        if (isHere(location) && !allowed) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        protect(event, event.getBlock().getLocation(), event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        protect(event, event.getBlock().getLocation(), event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        protect(event, event.getBlock().getLocation(), event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        protect(event, event.getBlock().getLocation(), event.getPlayer());
    }

    /** 상자, 통, 장식 단지에 넣은 아이템은 다음 파티가 가져가거나 방과 함께 사라지므로 열지 못하게 한다. 손에 든 것은 그대로 쓴다. */
    @EventHandler(ignoreCancelled = true)
    public void onUseContainer(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || !isHere(event.getClickedBlock().getLocation())) return;
        BlockState state = event.getClickedBlock().getState();
        if (state instanceof BlockInventoryHolder || state instanceof Campfire) event.setUseInteractedBlock(Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakEvent event) {
        protect(event, event.getEntity().getLocation(), null);
    }

    /** 약탈수가 잎을 부수거나 엔더맨이 블록을 드는 것. 떨어지는 블록도 막는다. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onChangeBlock(EntityChangeBlockEvent event) {
        protect(event, event.getBlock().getLocation(), null);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        if (isHere(event.getLocation())) event.blockList().clear();
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (isHere(event.getBlock().getLocation())) event.blockList().clear();
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        protect(event, event.getFrom(), null);
    }

    /** 다른 사람의 전리품끼리 합쳐지면 한 사람의 몫이 사라진다. */
    @EventHandler(ignoreCancelled = true)
    public void onMerge(ItemMergeEvent event) {
        if (isHere(event.getEntity().getLocation()) && !Objects.equals(event.getEntity().getOwner(), event.getTarget().getOwner())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!isHere(event.getEntity().getLocation())) return;
        UUID owner = event.getItem().getOwner();
        boolean allowed = event.getEntity() instanceof Player player && (owner == null || owner.equals(player.getUniqueId()));
        if (!allowed) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHopper(InventoryPickupItemEvent event) {
        protect(event, event.getItem().getLocation(), null);
    }

    /** 던전 공간은 서버를 켤 때마다 새로 짓는다. */
    @EventHandler
    public void onUnload(ChunkUnloadEvent event) {
        if (world.equals(event.getWorld())) event.setSaveChunk(false);
    }
}
