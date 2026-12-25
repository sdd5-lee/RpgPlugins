package org.Economy.utilityCore;

import org.Economy.utilityCore.nbtenchant.manager.EnchantManager;
import org.Economy.utilityCore.nbtenchant.manager.EnchantValue;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Consumer;

/** config.yml의 값. 명령어나 설정 창으로 바꾸면 바로 저장하고 적용한다. */
public final class UtilitySettings {

    /** 설정 파일에 쓰는 자리. */
    static final String RESPAWN = "spawn";
    static final String RETURN = "return_spawn";
    static final String RESPAWN_ENABLED = "spawn.enabled";
    static final String RETURN_SECONDS = "return_ticket.cast-seconds";
    public static final String SCANNER_ENABLED = "ore_scanner.enabled";

    static final int DEFAULT_RETURN_SECONDS = 5;
    static final int MAX_RETURN_SECONDS = 60;

    /** 켜질 때 월드가 아직 없을 수 있으므로 월드는 이름으로 둔다. */
    private record Place(String world, double x, double y, double z, float yaw, float pitch) {

        static Place read(ConfigurationSection yaml, String path) {
            String world = yaml.getString(path + ".world");
            return world == null ? null : new Place(world, yaml.getDouble(path + ".x"), yaml.getDouble(path + ".y"), yaml.getDouble(path + ".z"),
                    (float) yaml.getDouble(path + ".yaw"), (float) yaml.getDouble(path + ".pitch"));
        }

        Location location() {
            World found = Bukkit.getWorld(world);
            return found == null ? null : new Location(found, x, y, z, yaw, pitch);
        }
    }

    private final EnchantManager enchants;
    private Consumer<Consumer<ConfigurationSection>> writer;
    private boolean respawnEnabled = true;
    private Place respawn;
    private Place returnPlace;
    private int returnSeconds;
    private boolean scannerEnabled;

    public UtilitySettings(JavaPlugin plugin, EnchantManager enchants) {
        this.enchants = enchants;
        Consumer<String> problems = problem -> plugin.getLogger().warning("config.yml: " + problem);
        writer = edit -> {
            edit.accept(plugin.getConfig());
            plugin.saveConfig();
            read(plugin.getConfig(), problems).run();
        };
        read(plugin.getConfig(), problems).run();
    }

    /** 설정 창과 명령어가 같은 방법으로 저장하게 한다. */
    void setWriter(Consumer<Consumer<ConfigurationSection>> writer) {
        this.writer = writer;
    }

    /** @return 읽은 값을 적용하는 일 */
    Runnable read(ConfigurationSection yaml, Consumer<String> problems) {
        Map<EnchantValue, Double> values = new EnumMap<>(EnchantValue.class);
        for (EnchantValue value : EnchantValue.values()) {
            if (!yaml.contains(value.path())) continue;
            double number = yaml.getDouble(value.path(), -1);
            if (number >= 0 && number <= value.max()) values.put(value, number);
            else problems.accept(value.path() + "에는 0부터 " + (long) value.max() + "까지 쓸 수 있습니다: " + yaml.get(value.path()));
        }
        boolean enabled = yaml.getBoolean(RESPAWN_ENABLED, true);
        Place nextRespawn = Place.read(yaml, RESPAWN);
        Place nextReturn = Place.read(yaml, RETURN);
        int seconds = yaml.getInt(RETURN_SECONDS, DEFAULT_RETURN_SECONDS);
        if (seconds < 0 || seconds > MAX_RETURN_SECONDS) {
            problems.accept(RETURN_SECONDS + "에는 0부터 " + MAX_RETURN_SECONDS + "까지 쓸 수 있습니다: " + seconds);
            seconds = DEFAULT_RETURN_SECONDS;
        }
        int nextSeconds = seconds;
        boolean scanner = yaml.getBoolean(SCANNER_ENABLED, false);
        return () -> {
            respawnEnabled = enabled;
            respawn = nextRespawn;
            returnPlace = nextReturn;
            returnSeconds = nextSeconds;
            scannerEnabled = scanner;
            if (enchants.setValues(values)) Bukkit.getOnlinePlayers().forEach(enchants::refreshPlayer);
        };
    }

    /** 정한 곳에서 부활하는지. */
    public boolean isRespawnEnabled() {
        return respawnEnabled;
    }

    public void setRespawnEnabled(boolean enabled) {
        writer.accept(yaml -> yaml.set(RESPAWN_ENABLED, enabled));
    }

    /** 부활 장소. 정하지 않았거나 월드가 없으면 null. */
    public Location getRespawn() {
        return respawn == null ? null : respawn.location();
    }

    public void setRespawn(Location location) {
        write(RESPAWN, location);
    }

    public boolean hasReturnPlace() {
        return returnPlace != null;
    }

    /** 귀환권의 도착 장소. 정하지 않았거나 월드가 없으면 null. */
    public Location getReturnPlace() {
        return returnPlace == null ? null : returnPlace.location();
    }

    public void setReturnPlace(Location location) {
        write(RETURN, location);
    }

    /** 귀환권을 쓰고 이동할 때까지 걸리는 시간. 0이면 바로 이동한다. */
    public int getReturnSeconds() {
        return returnSeconds;
    }

    /** 광물 탐지기를 쓸 수 있는지. */
    public boolean isScannerEnabled() {
        return scannerEnabled;
    }

    private void write(String path, Location location) {
        writer.accept(yaml -> {
            yaml.set(path + ".world", location.getWorld().getName());
            yaml.set(path + ".x", location.getX());
            yaml.set(path + ".y", location.getY());
            yaml.set(path + ".z", location.getZ());
            yaml.set(path + ".yaw", (double) location.getYaw());
            yaml.set(path + ".pitch", (double) location.getPitch());
        });
    }
}
