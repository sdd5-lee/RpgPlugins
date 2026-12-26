package org.rpg.rpgDungeon.wand;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.RayTraceResult;
import org.rpg.rpgDungeon.RpgDungeon;
import org.rpg.rpgDungeon.boss.Ground;
import org.rpg.rpgDungeon.content.Boss;
import org.rpg.rpgDungeon.run.FieldBoss;
import org.rpg.rpgDungeon.run.Text;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** 완드를 우클릭하면 보스 목록을 열고, 좌클릭하면 보고 있는 땅에 소환한다. */
public final class WandListener implements Listener {

    private static final double RANGE = 50;
    /** 한 번 쓴 뒤 이만큼은 좌클릭을 무시한다. 두 번 소환되거나, 문을 우클릭할 때 팔을 흔드는 것이 좌클릭으로 들어오는 것을 막는다. */
    private static final long DELAY_NANOS = 500_000_000;

    private final RpgDungeon plugin;
    private final BossWand wand;
    private final Map<UUID, Long> lastUse = new HashMap<>();

    public WandListener(RpgDungeon plugin, BossWand wand) {
        this.plugin = plugin;
        this.wand = wand;
    }

    // 허공 클릭은 처음부터 취소된 상태로 들어오므로 ignoreCancelled를 쓰지 않는다
    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(PlayerInteractEvent event) {
        if (event.getAction() == Action.PHYSICAL || event.getHand() != EquipmentSlot.HAND || !wand.is(event.getItem())) return;
        event.setCancelled(true); // 크리에이티브 모드에서 블록이 부서지거나 문이 열리지 않게 한다
        if (event.getAction() == Action.LEFT_CLICK_AIR || event.getAction() == Action.LEFT_CLICK_BLOCK) summon(event.getPlayer());
        else openMenu(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onUseEntity(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !holdsWand(event.getPlayer())) return;
        event.setCancelled(true);
        openMenu(event.getPlayer());
    }

    /** 완드로는 아무것도 때리지 않는다. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && holdsWand(player)) event.setCancelled(true);
    }

    private boolean holdsWand(Player player) {
        return wand.is(player.getInventory().getItemInMainHand());
    }

    private void openMenu(Player player) {
        lastUse.put(player.getUniqueId(), System.nanoTime());
        if (isAllowed(player)) new WandMenu(plugin, wand).open(player);
    }

    private boolean isAllowed(Player player) {
        if (player.hasPermission("rpgdungeon.admin")) return true;
        tell(player, "§c운영자만 쓸 수 있습니다.");
        return false;
    }

    private void tell(Player player, String message) {
        plugin.core().sendNotice(player, Text.BOSS_PREFIX + message);
    }

    private void summon(Player player) {
        Long last = lastUse.put(player.getUniqueId(), System.nanoTime());
        if (last != null && System.nanoTime() - last < DELAY_NANOS || !isAllowed(player)) return;
        Boss boss = plugin.content().bosses().get(wand.chosen(player.getInventory().getItemInMainHand()));
        if (boss == null) {
            tell(player, "먼저 우클릭해서 보스를 고르세요.");
            return;
        }
        if (plugin.runs().isDungeonWorld(player.getLocation())) {
            tell(player, "§c던전 안에서는 소환할 수 없습니다.");
            return;
        }
        Location place = findPlace(player);
        if (place == null) {
            tell(player, "소환할 땅을 보고 좌클릭하세요. " + (int) RANGE + "블록까지 닿습니다.");
            return;
        }
        FieldBoss summoned = plugin.fields().summon(boss, place);
        if (summoned == null) {
            tell(player, "§c" + boss.name() + "을(를) 부르지 못했습니다. /던전관리 확인으로 빠진 것을 살펴보세요.");
            return;
        }
        player.sendMessage(Text.BOSS_PREFIX + boss.name() + "을(를) 소환했습니다. §7체력은 " + summoned.players() + "명 기준입니다."
                + (summoned.standing().contains(player) ? "" : " 크리에이티브와 관전 모드인 유저는 공격하지 않습니다."));
    }

    /** 보고 있는 땅. 벽이나 천장을 보고 있으면 그 앞의 바닥이다. 너무 멀면 null. */
    private static Location findPlace(Player player) {
        Location eye = player.getEyeLocation();
        RayTraceResult hit = eye.getWorld().rayTraceBlocks(eye, eye.getDirection(), RANGE, FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlockFace() == null) return null;
        Location place = Ground.below(hit.getHitPosition().toLocation(eye.getWorld()).add(hit.getHitBlockFace().getDirection().multiply(0.5)));
        place.setYaw(eye.getYaw() + 180); // 부른 사람을 보게 한다
        return place;
    }
}
