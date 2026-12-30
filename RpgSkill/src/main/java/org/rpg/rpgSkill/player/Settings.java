package org.rpg.rpgSkill.player;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.rpg.rpgSkill.skill.LevelValue;
import org.rpg.rpgStat.api.RpgStatApi;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** config.yml */
public final class Settings {

    private record Area(String world, double[] from, double[] to) {
        boolean contains(Location at) {
            if (at.getWorld() == null || !at.getWorld().getName().equals(world)) return false;
            double[] point = {at.getX(), at.getY(), at.getZ()};
            for (int i = 0; i < 3; i++) {
                // 끝 칸까지 포함한다
                if (point[i] < Math.min(from[i], to[i]) || point[i] >= Math.max(from[i], to[i]) + 1) return false;
            }
            return true;
        }
    }

    final int pointsPerLevel;
    public final int defaultMaxLevel;
    public final LevelValue defaultTier;
    final boolean combatLock;
    /** 스킬 창에 미리 보여 주는, 아직 배우지 않은 스킬의 수. */
    final int previewCount;
    /** 번호 키로도 스킬을 쓰는지. */
    public final boolean numberKeys;
    /** 좌클릭하면 화살을 쏘는 무기 종류와, 마법 구슬을 쏘는 무기 종류. */
    public final Set<String> arrowWeapons;
    public final Set<String> boltWeapons;
    /** 우클릭하면 언제나 막는 무기 종류. 우클릭 칸의 스킬은 번호 키로 쓴다. */
    final Set<String> blockWeapons;
    public final double arrowsPerSecond;
    public final double boltRange;
    private final List<Area> respecAreas = new ArrayList<>();
    private final List<String> weaponPatterns;

    public Settings(ConfigurationSection config, Consumer<String> problems) {
        pointsPerLevel = Math.max(0, config.getInt("points-per-level", 2));
        defaultMaxLevel = Math.max(1, config.getInt("default-max-level", 20));
        Map<Integer, Double> tiers = new HashMap<>();
        tiers.put(1, 1.0);
        tiers.put(config.getInt("tier-2-level", 10), 2.0);
        tiers.put(config.getInt("tier-3-level", 20), 3.0);
        defaultTier = LevelValue.steps(tiers);
        previewCount = Math.max(0, config.getInt("preview-count", 3));
        combatLock = config.getBoolean("combat-lock", true);
        numberKeys = config.getBoolean("number-keys", true);
        arrowWeapons = names(config, "arrow-weapons", "bow");
        boltWeapons = names(config, "bolt-weapons", "staff");
        blockWeapons = names(config, "block-weapons", "shield");
        arrowsPerSecond = Math.clamp(config.getDouble("arrows-per-second", 1), 0.1, 10);
        boltRange = Math.clamp(config.getDouble("bolt-range", 20), 1, 64);
        weaponPatterns = config.getStringList("weapon-items").stream().map(name -> name.toUpperCase(Locale.ROOT)).toList();
        for (Map<?, ?> raw : config.getMapList("respec-areas")) {
            double[] from = point(raw.get("from"));
            double[] to = point(raw.get("to"));
            if (raw.get("world") == null || from == null || to == null) {
                problems.accept("respec-areas의 구역을 읽지 못해 건너뜁니다: " + raw);
                continue;
            }
            respecAreas.add(new Area(raw.get("world").toString(), from, to));
        }
    }

    /** 전에 만든 설정 파일에는 없는 항목이라 기본값을 쓴다. */
    private static Set<String> names(ConfigurationSection config, String path, String fallback) {
        return config.isList(path) ? Set.copyOf(config.getStringList(path)) : Set.of(fallback);
    }

    private static double[] point(Object raw) {
        if (!(raw instanceof List<?> list) || list.size() != 3) return null;
        double[] result = new double[3];
        for (int i = 0; i < 3; i++) {
            if (!(list.get(i) instanceof Number number)) return null;
            result[i] = number.doubleValue();
        }
        return result;
    }

    /** 구역을 하나도 정하지 않았으면 어디서나 된다. */
    boolean isRespecArea(Location at) {
        return respecAreas.isEmpty() || respecAreas.stream().anyMatch(area -> area.contains(at));
    }

    /** 바닐라 무기이거나, RPG 장비가 피해 종류를 적어 둔 무기. */
    boolean isWeapon(ItemStack item) {
        NamespacedKey kind = RpgStatApi.DAMAGE_KIND_KEY;
        if (item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(kind, PersistentDataType.STRING)) return true;
        String name = item.getType().name();
        return weaponPatterns.stream().anyMatch(pattern -> pattern.startsWith("*")
                ? name.endsWith(pattern.substring(1)) : name.equals(pattern));
    }
}
