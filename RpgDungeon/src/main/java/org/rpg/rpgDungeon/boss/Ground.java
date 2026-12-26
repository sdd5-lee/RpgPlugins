package org.rpg.rpgDungeon.boss;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.rpg.rpgDungeon.run.Arena;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** 설 수 있는 자리를 찾는다. */
public final class Ground {

    private static final int UP = 3;
    private static final int DOWN = 12;
    private static final double DEPTH = 30;

    private Ground() {
    }

    /** 공중의 자리를 그 아래의 바닥으로 내린다. 바닥이 너무 멀면 그대로 둔다. */
    public static Location below(Location place) {
        RayTraceResult ground = place.getWorld().rayTraceBlocks(place, new Vector(0, -1, 0), DEPTH, FluidCollisionMode.NEVER, true);
        if (ground != null) place.setY(ground.getHitPosition().getY());
        return place;
    }

    /** 가장 가까운 바닥. 찾지 못했거나 방 밖이면 null. */
    public static Location find(Arena arena, Location location) {
        Block block = location.getBlock();
        for (int i = UP; i >= -DOWN; i--) {
            Block feet = block.getRelative(0, i, 0);
            if (!feet.isPassable() || !feet.getRelative(0, 1, 0).isPassable() || feet.getRelative(0, -1, 0).isPassable()) continue;
            Location result = location.clone();
            result.setY(feet.getY());
            return arena.contains(result) ? result : null;
        }
        return null;
    }

    public static Location findOr(Arena arena, Location location, Location fallback) {
        Location found = find(arena, location);
        return found != null ? found : fallback;
    }

    /** 가운데 둘레의 원 위에 고르게 놓은 자리들. */
    public static List<Location> ring(Arena arena, Location center, int count, double distance) {
        List<Location> result = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2 * i / count;
            result.add(findOr(arena, center.clone().add(Math.sin(angle) * distance, 0, -Math.cos(angle) * distance), center));
        }
        return result;
    }

    /**
     * 방에 정해 둔 자리에서 아무거나 고르고, 정해 두지 않았으면 가운데 둘레에 놓는다.
     * 정해 둔 자리가 모자라면 있는 만큼만 준다.
     */
    public static List<Location> spots(Arena arena, String name, int count, double distance) {
        List<Location> named = new ArrayList<>(arena.spots(name));
        if (named.isEmpty()) return ring(arena, arena.center(), count, distance);
        Collections.shuffle(named);
        return named.subList(0, Math.min(count, named.size()));
    }
}
