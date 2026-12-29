package org.rpg.rpgDungeon.listener;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.rpg.rpgDungeon.content.Dungeon;
import org.rpg.rpgDungeon.content.Point;
import org.rpg.rpgDungeon.content.Room;
import org.rpg.rpgDungeon.run.Services;
import org.rpg.rpgDungeon.run.Text;

/**
 * 맵에 지은 방의 원본으로 걸어 들어가지 못하게 막는다. 던전은 /던전으로만 들어간다.
 * 입구를 정한 던전만 본다. 입구와 들어오는 자리의 가운데에서 방 쪽으로 넘어가면 들어간 것이다.
 */
public final class GateListener implements Listener {

    private final Services services;

    public GateListener(Services services) {
        this.services = services;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY() && from.getBlockZ() == to.getBlockZ()) return;
        Player player = event.getPlayer();
        if (!services.content().settings().closeGates() || player.getGameMode() == GameMode.CREATIVE || player.getGameMode() == GameMode.SPECTATOR) return;
        for (Dungeon dungeon : services.content().dungeons().all()) {
            if (!isBehindGate(dungeon, to)) continue;
            // 이미 들어와 있거나 공중에서 넘어오면 제자리로 되돌려도 다시 들어가므로 입구로 보낸다
            boolean stay = player.isOnGround() && !isBehindGate(dungeon, from);
            event.setTo(stay ? keepLook(from, to) : gateOf(dungeon, to));
            if (!stay) player.setFallDistance(0);
            services.core().sendNotice(player, Text.PREFIX + dungeon.name() + "§f에는 걸어서 들어갈 수 없습니다. §e/던전§f에서 골라 주세요. 파티면 파티장이 고릅니다.");
            return;
        }
    }

    private static Location keepLook(Location place, Location look) {
        Location result = place.clone();
        result.setYaw(look.getYaw());
        result.setPitch(look.getPitch());
        return result;
    }

    private static Location gateOf(Dungeon dungeon, Location look) {
        Dungeon.Gate gate = dungeon.gate();
        return new Location(look.getWorld(), gate.x(), gate.y(), gate.z(), look.getYaw(), look.getPitch());
    }

    private boolean isBehindGate(Dungeon dungeon, Location location) {
        Dungeon.Gate gate = dungeon.gate();
        World world = location.getWorld();
        if (gate == null || world == null || !world.getName().equals(gate.world())) return false;
        Room room = dungeon.room() == null ? null : services.content().rooms().get(dungeon.room());
        if (room == null || room.problem() != null || !gate.world().equals(room.layout().world())) return false;
        if (!room.layout().contains(location.getX(), location.getY(), location.getZ())) return false;
        Point entrance = room.entrance();
        double dx = entrance.x() - gate.x();
        double dz = entrance.z() - gate.z();
        double beyond = (location.getX() - (entrance.x() + gate.x()) / 2) * dx + (location.getZ() - (entrance.z() + gate.z()) / 2) * dz;
        if (beyond <= 0) return false;
        // 지붕이 있는 방이면 그 위의 땅은 방이 아니다. 돌무덤의 언덕은 걸어 다닐 수 있어야 한다
        return !isCovered(world, entrance.x(), entrance.y(), entrance.z()) || isCovered(world, location.getX(), location.getY(), location.getZ());
    }

    private static boolean isCovered(World world, double x, double y, double z) {
        return world.getHighestBlockYAt((int) Math.floor(x), (int) Math.floor(z)) > y + 1;
    }
}
