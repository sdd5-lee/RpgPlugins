package org.rpg.rpgMob.ground;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.rpg.rpgMob.content.DefinitionStore;
import org.rpg.rpgMob.content.Settings;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/** 누가 어느 사냥터에 있는지 알고, 들어갈 때 권장 레벨을 보여 준다. 1초마다 {@link #update}를 부른다. */
public final class Grounds {

    private final DefinitionStore<Ground> store;
    private final Supplier<Settings> settings;
    private final IdleTracker idle;
    private final Map<UUID, String> inside = new HashMap<>();

    public Grounds(DefinitionStore<Ground> store, Supplier<Settings> settings, IdleTracker idle) {
        this.store = store;
        this.settings = settings;
        this.idle = idle;
    }

    public DefinitionStore<Ground> store() {
        return store;
    }

    /** 겹치면 먼저 적은 사냥터. 없으면 null. */
    public Ground at(Location location) {
        for (Ground ground : store.all()) {
            if (ground.contains(location)) return ground;
        }
        return null;
    }

    public void update(Player player, int level) {
        Ground ground = at(player.getLocation());
        String before = ground == null ? inside.remove(player.getUniqueId()) : inside.put(player.getUniqueId(), ground.id());
        if (ground == null || ground.id().equals(before) || !settings.get().groundTitle()) return;
        String color = level < ground.minLevel() ? "§c" : level > ground.maxLevel() ? "§7" : "§a";
        player.sendTitle("§f" + ground.name(), color + "권장 레벨 " + ground.minLevel() + "~" + ground.maxLevel(), 10, 50, 10);
    }

    public void forget(Player player) {
        inside.remove(player.getUniqueId());
    }

    /** 자리를 비우지 않은 유저만 센다. */
    public int players(Ground ground) {
        int count = 0;
        for (Map.Entry<UUID, String> entry : inside.entrySet()) {
            if (!entry.getValue().equals(ground.id())) continue;
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && !idle.isIdle(player)) count++;
        }
        return count;
    }
}
