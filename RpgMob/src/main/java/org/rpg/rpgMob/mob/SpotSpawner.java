package org.rpg.rpgMob.mob;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.rpg.rpgMob.api.SpawnOptions;
import org.rpg.rpgMob.ground.Ground;
import org.rpg.rpgMob.ground.Grounds;
import org.rpg.rpgMob.ground.IdleTracker;
import org.rpg.rpgMob.ground.Spot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** 1초마다 사냥터의 자리에 몬스터를 채운다. 몬스터는 저장하지 않으므로 서버를 켤 때마다 새로 나온다. */
public final class SpotSpawner implements Runnable {

    /** 유저가 이 안에 있을 때만 나온다. */
    private static final double ACTIVATION_RANGE = 48;
    /** 이보다 멀리 끌려가면 체력을 채우고 자리로 돌려보낸다. 멀리서 안전하게 잡는 것을 막는다. */
    private static final double LEASH_RANGE = 24;
    /** 싸우지 않을 때는 이보다 멀어지면 걸어서 돌아온다. */
    private static final double IDLE_RANGE = 5;
    /** 유저가 모두 떠난 뒤 몬스터가 남아 있는 시간(초). */
    private static final int KEEP_SECONDS = 30;
    private static final int SPAWNS_PER_SECOND = 4;
    /** 가운데보다 이만큼 높거나 낮은 땅까지 찾는다. */
    private static final int HEIGHT_RANGE = 3;
    private static final int CELL_TRIES = 8;
    /** 가장 큰 일반 몬스터가 설 수 있는 높이. */
    private static final int HEADROOM = 3;

    private static final class Slot {
        private final String mob;
        private LivingEntity entity;
        private long readyAt;

        private Slot(String mob) {
            this.mob = mob;
        }

        private boolean isAlive() {
            return entity != null && entity.isValid();
        }
    }

    private static final class Pack {
        private final Spot spot;
        private final List<Slot> slots;
        private long visitedAt;

        private Pack(Spot spot) {
            this.spot = spot;
            this.slots = spot.order().stream().map(Slot::new).toList();
        }
    }

    private final Grounds grounds;
    private final IdleTracker idle;
    private final MobSpawns spawns;
    private final Map<String, Pack> packs = new HashMap<>();
    private long now;

    public SpotSpawner(Grounds grounds, IdleTracker idle, MobSpawns spawns) {
        this.grounds = grounds;
        this.idle = idle;
        this.spawns = spawns;
    }

    @Override
    public void run() {
        now++;
        Set<String> kept = new HashSet<>();
        for (Ground ground : grounds.store().all()) {
            for (Spot spot : ground.spots()) {
                kept.add(key(ground, spot));
                update(key(ground, spot), spot);
            }
        }
        for (String gone : Set.copyOf(packs.keySet())) if (!kept.contains(gone)) empty(packs.remove(gone));
    }

    private static String key(Ground ground, Spot spot) {
        return ground.id() + "." + spot.id();
    }

    /** 이 자리에 살아 있는 몬스터의 수. */
    public int alive(Ground ground, Spot spot) {
        Pack pack = packs.get(key(ground, spot));
        return pack == null ? 0 : (int) pack.slots.stream().filter(Slot::isAlive).count();
    }

    /** 자리에서 나온 몬스터를 모두 없앤다. */
    public void clear() {
        packs.values().forEach(SpotSpawner::empty);
        packs.clear();
    }

    private static void empty(Pack pack) {
        for (Slot slot : pack.slots) {
            if (slot.isAlive()) slot.entity.remove();
            slot.entity = null;
        }
    }

    private void update(String key, Spot spot) {
        Pack pack = packs.get(key);
        if (pack == null || !pack.spot.equals(spot)) {
            if (pack != null) empty(pack);
            pack = new Pack(spot);
            packs.put(key, pack);
        }
        Location center = spot.center();
        if (center == null || !center.getWorld().isChunkLoaded(center.getBlockX() >> 4, center.getBlockZ() >> 4)) return;
        for (Slot slot : pack.slots) check(slot, spot, center);

        int players = players(center);
        if (players > 0) {
            pack.visitedAt = now;
            fill(pack, center, spot.count(players));
        } else if (now - pack.visitedAt > KEEP_SECONDS) {
            empty(pack);
        }
    }

    /** 자리를 비운 유저는 세지 않는다. */
    private int players(Location center) {
        int count = 0;
        for (Player player : center.getWorld().getPlayers()) {
            if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR || idle.isIdle(player)) continue;
            if (player.getLocation().distanceSquared(center) <= ACTIVATION_RANGE * ACTIVATION_RANGE) count++;
        }
        return count;
    }

    private void check(Slot slot, Spot spot, Location center) {
        if (slot.entity == null) return;
        if (!slot.entity.isValid()) {
            // 잡힌 것이 아니라 청크와 함께 사라졌으면 기다리지 않는다
            slot.readyAt = slot.entity.getHealth() <= 0 ? now + spot.respawnSeconds() : now;
            slot.entity = null;
            return;
        }
        double distance = slot.entity.getWorld() == center.getWorld() ? slot.entity.getLocation().distance(center) : Double.MAX_VALUE;
        Mob mob = slot.entity instanceof Mob found ? found : null;
        if (distance > LEASH_RANGE) {
            Location cell = findCell(center);
            slot.entity.teleport(cell == null ? center : cell);
            if (mob != null) mob.setTarget(null);
            AttributeInstance health = slot.entity.getAttribute(Attribute.MAX_HEALTH);
            if (health != null) slot.entity.setHealth(health.getValue());
        } else if (distance > IDLE_RANGE && mob != null && mob.getTarget() == null) {
            Location cell = findCell(center);
            if (cell != null) spawns.engine().walk(mob, cell);
        }
    }

    private void fill(Pack pack, Location center, int count) {
        int spawned = 0;
        for (Slot slot : pack.slots.subList(0, count)) {
            if (slot.entity != null || slot.readyAt > now) continue;
            if (spawned++ == SPAWNS_PER_SECOND) return;
            slot.entity = spawn(slot.mob, pack.spot, center);
        }
    }

    /** 지금 나올 수 없으면 null. */
    private LivingEntity spawn(String mob, Spot spot, Location center) {
        Location cell = findCell(center);
        if (cell == null || !spawns.canSpawn(mob) || !spawns.allows(mob, cell)) return null;
        LivingEntity entity = spawns.spawn(mob, cell, ThreadLocalRandom.current().nextInt(spot.minLevel(), spot.maxLevel() + 1), SpawnOptions.DEFAULT);
        if (entity != null) entity.setPersistent(false);
        return entity;
    }

    /** 7×7칸 안에서 설 수 있는 곳을 무작위로 고른다. 찾지 못하면 null. */
    private static Location findCell(Location center) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < CELL_TRIES; i++) {
            Block block = center.getBlock().getRelative(random.nextInt(-Spot.RADIUS, Spot.RADIUS + 1), 0, random.nextInt(-Spot.RADIUS, Spot.RADIUS + 1));
            for (int height = 0; height <= HEIGHT_RANGE; height++) {
                for (Block floor : List.of(block.getRelative(0, height, 0), block.getRelative(0, -height, 0))) {
                    if (canStand(floor)) return floor.getLocation().add(0.5, 0, 0.5).setDirection(center.getDirection().rotateAroundY(random.nextDouble(2 * Math.PI)));
                }
            }
        }
        return null;
    }

    private static boolean canStand(Block feet) {
        if (feet.getRelative(0, -1, 0).isPassable()) return false;
        for (int height = 0; height < HEADROOM; height++) {
            Block block = feet.getRelative(0, height, 0);
            if (!block.isPassable() || block.isLiquid()) return false;
        }
        return true;
    }
}
