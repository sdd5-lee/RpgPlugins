package org.rpg.rpgDungeon.run;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgStat.api.RpgStatApi;

/** 던전에 들어가고 나오는 일. 들어온 자리를 저장해 두어 서버가 갑자기 꺼져도 돌려보낼 수 있다. */
public final class Passage {

    public static final String MODULE = "RpgDungeon";
    private static final String RETURN = "return";
    private static final String DEBUFF = "debuff";

    private final RpgCoreApi core;
    private final RpgStatApi stats;
    /** 우리가 옮기는 중이면 true. 유저가 스스로 나간 것과 구분한다. */
    private boolean moving;

    public Passage(RpgCoreApi core, RpgStatApi stats) {
        this.core = core;
        this.stats = stats;
    }

    boolean moving() {
        return moving;
    }

    void enter(Player player, Location destination) {
        ConfigurationSection data = core.getData(player, MODULE);
        if (!data.isConfigurationSection(RETURN)) {
            ConfigurationSection back = data.createSection(RETURN);
            Location from = player.getLocation();
            back.set("world", from.getWorld().getName());
            back.set("x", from.getX());
            back.set("y", from.getY());
            back.set("z", from.getZ());
            back.set("yaw", (double) from.getYaw());
            back.set("pitch", (double) from.getPitch());
            back.set("mode", player.getGameMode().name());
            core.markChanged(player);
        }
        player.closeInventory();
        player.leaveVehicle();
        teleport(player, destination);
        player.setGameMode(GameMode.ADVENTURE);
    }

    void teleport(Player player, Location destination) {
        moving = true;
        try {
            player.setFallDistance(0);
            player.teleport(destination);
        } finally {
            moving = false;
        }
    }

    public boolean isInside(Player player) {
        return core.getData(player, MODULE).isConfigurationSection(RETURN);
    }

    /** 보스전 디버프를 건다. 서버가 갑자기 꺼져도 풀 수 있게 이름을 저장한다. */
    void restrict(Player player, String debuff, int tier) {
        core.getData(player, MODULE).set(RETURN + "." + DEBUFF, debuff);
        core.markChanged(player);
        stats.applyBuff(player, debuff, tier, 0, null);
    }

    void unrestrict(Player player) {
        ConfigurationSection data = core.getData(player, MODULE);
        String debuff = data.getString(RETURN + "." + DEBUFF);
        if (debuff == null) return;
        stats.removeBuff(player, debuff);
        data.set(RETURN + "." + DEBUFF, null);
        core.markChanged(player);
    }

    /** 들어온 자리로 돌려보낸다. */
    public void leave(Player player) {
        ConfigurationSection back = core.getData(player, MODULE).getConfigurationSection(RETURN);
        Location destination = back == null ? null : read(back);
        restore(player);
        teleport(player, destination != null ? destination : Bukkit.getWorlds().getFirst().getSpawnLocation());
    }

    /** 이미 다른 곳으로 옮겨진 유저의 게임 모드와 디버프만 되돌린다. */
    void restore(Player player) {
        unrestrict(player);
        ConfigurationSection data = core.getData(player, MODULE);
        ConfigurationSection back = data.getConfigurationSection(RETURN);
        if (back == null) {
            if (player.getGameMode() == GameMode.SPECTATOR) player.setGameMode(Bukkit.getDefaultGameMode());
            return;
        }
        player.setGameMode(GameMode.valueOf(back.getString("mode", GameMode.SURVIVAL.name())));
        data.set(RETURN, null);
        core.markChanged(player);
    }

    private static Location read(ConfigurationSection back) {
        World world = Bukkit.getWorld(back.getString("world", ""));
        return world == null ? null : new Location(world, back.getDouble("x"), back.getDouble("y"), back.getDouble("z"),
                (float) back.getDouble("yaw"), (float) back.getDouble("pitch"));
    }
}
