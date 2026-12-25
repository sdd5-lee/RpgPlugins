package org.rpg.rpgMob.ground;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgMob.content.Yaml;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 사냥터에서 몬스터가 나오는 자리. 가운데에서 {@link #RADIUS}칸 안(7×7칸)에서만 나온다.
 *
 * @param at             가운데 블록. 아직 정하지 않았으면 null
 * @param mobs           한 명이 있을 때 나오는 몬스터와 수
 * @param perPlayer      한 명 늘 때마다 더 나오는 수. 모두 합쳐 {@link #MAX_MOBS}마리를 넘지 않는다
 * @param respawnSeconds 죽은 뒤 다시 나올 때까지의 시간
 */
public record Spot(String id, Center at, int minLevel, int maxLevel, Map<String, Integer> mobs, int perPlayer, int respawnSeconds) {

    public static final int RADIUS = 3;
    public static final int MAX_MOBS = 12;
    public static final int DEFAULT_RESPAWN = 5;

    public Spot {
        mobs = Collections.unmodifiableMap(new LinkedHashMap<>(mobs));
    }

    public record Center(String world, int x, int y, int z) {
    }

    /** 가운데 블록의 위. 정하지 않았거나 월드가 없으면 null. */
    public Location center() {
        World world = at == null ? null : Bukkit.getWorld(at.world());
        return world == null ? null : new Location(world, at.x() + 0.5, at.y(), at.z() + 0.5);
    }

    /** 근처의 유저 수에 따라 동시에 나오는 몬스터의 수. */
    public int count(int players) {
        return mobs.isEmpty() ? 0 : Math.min(MAX_MOBS, total(mobs) + perPlayer * Math.max(0, players - 1));
    }

    /** 가장 많이 나올 때의 몬스터를 채우는 순서대로. 사람이 늘어서 더 나오는 것은 종류를 돌아가며 채운다. */
    public List<String> order() {
        List<String> order = new ArrayList<>();
        mobs.forEach((mob, count) -> order.addAll(Collections.nCopies(count, mob)));
        List<String> kinds = List.copyOf(mobs.keySet());
        int limit = count(MAX_MOBS + 1);
        for (int i = 0; order.size() < limit; i++) order.add(kinds.get(i % kinds.size()));
        return order;
    }

    private static int total(Map<String, Integer> mobs) {
        return mobs.values().stream().mapToInt(Integer::intValue).sum();
    }

    static Spot read(String id, ConfigurationSection section) {
        int[] levels = Yaml.levels(section);
        Map<String, Integer> mobs = new LinkedHashMap<>();
        ConfigurationSection counts = section.getConfigurationSection("mobs");
        if (counts != null) {
            for (String mob : counts.getKeys(false)) {
                if (!(counts.get(mob) instanceof Integer count) || count < 1) throw new IllegalArgumentException(mob + "의 수에는 1 이상의 정수가 필요합니다");
                mobs.put(mob, count);
            }
        }
        if (total(mobs) > MAX_MOBS) throw new IllegalArgumentException("한 자리에는 몬스터를 " + MAX_MOBS + "마리까지 놓을 수 있습니다");
        return new Spot(id, center(section.getConfigurationSection("place")), levels[0], levels[1], mobs,
                Yaml.whole(section, "per-player", 0, 0), Yaml.whole(section, "respawn", DEFAULT_RESPAWN, 1));
    }

    private static Center center(ConfigurationSection place) {
        if (place == null) return null;
        String world = place.getString("world", "");
        if (world.isEmpty() || !place.isSet("x") || !place.isSet("y") || !place.isSet("z")) throw new IllegalArgumentException("place에는 world, x, y, z가 필요합니다");
        return new Center(world, Location.locToBlock(place.getDouble("x")), Location.locToBlock(place.getDouble("y")), Location.locToBlock(place.getDouble("z")));
    }
}
