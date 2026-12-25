package org.rpg.rpgStat.listener;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgStat.core.StatService;
import org.rpg.rpgStat.player.PlayerData;
import org.rpg.rpgStat.player.PlayerDataStore;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/** 접속, 종료, 사망, 회복을 처리한다. */
public final class PlayerListener implements Listener {

    private static final String LOAD_FAILED = "§c스탯 정보를 불러오지 못했습니다. 잠시 후 다시 접속하고, 계속되면 관리자에게 알려 주세요.";

    private final JavaPlugin plugin;
    private final StatService service;
    private final PlayerDataStore store;
    private final VanillaEquipment equipment;
    private final Map<UUID, PlayerData> loaded = new ConcurrentHashMap<>();

    public PlayerListener(JavaPlugin plugin, StatService service, PlayerDataStore store, VanillaEquipment equipment) {
        this.plugin = plugin;
        this.service = service;
        this.store = store;
        this.equipment = equipment;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) return;
        try {
            loaded.put(event.getUniqueId(), store.load(event.getUniqueId()));
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "스탯을 불러오지 못해 접속을 막았습니다: " + event.getUniqueId(), e);
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, LOAD_FAILED);
        }
    }

    // 다른 플러그인이 접속 이벤트에서 스탯을 쓸 수 있도록 가장 먼저 처리한다
    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        join(event.getPlayer());
    }

    /** 서버가 켜진 채로 플러그인이 다시 켜졌을 때도 쓴다. */
    public void join(Player player) {
        PlayerData data = loaded.remove(player.getUniqueId());
        if (data == null) {
            try {
                data = store.load(player.getUniqueId());
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "스탯을 불러오지 못했습니다: " + player.getUniqueId(), e);
                Bukkit.getScheduler().runTask(plugin, () -> player.kickPlayer(LOAD_FAILED));
                return;
            }
        }
        service.join(player, data);
        equipment.refresh(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        service.quit(event.getPlayer());
        equipment.forget(event.getPlayer());
        loaded.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent event) {
        service.clearBuffs(event.getEntity(), false);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        // 부활 처리가 끝난 뒤에야 속성과 체력을 바꿀 수 있다
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.isDead() || !service.hasOwnStats(player)) return;
            service.recalculate(player);
            player.setHealth(service.maxHealth(player));
        });
    }

    /** 서버가 비정상 종료되면 몬스터에 남을 수 있는 속성을 지운다. */
    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent event) {
        for (Entity entity : event.getEntities()) {
            if (entity instanceof LivingEntity living && !(living instanceof Player)) service.clearAttributes(living);
        }
    }

    /** 기절한 동안에는 아이템과 블록도 쓸 수 없다. */
    // 허공 클릭은 처음부터 취소된 상태로 들어오므로 ignoreCancelled를 쓰지 않는다
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!service.canAttack(event.getPlayer())) event.setCancelled(true);
    }

    /** 음식과 물약의 회복을 최대 체력에 맞춰 늘리고 치유감소를 반영한다. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof LivingEntity living) || !service.isManaged(living)) return;
        double amount = event.getAmount() * service.healingMultiplier(living);
        switch (event.getRegainReason()) {
            case EATING, SATIATED, MAGIC, MAGIC_REGEN -> amount *= service.consumableMultiplier(living);
            default -> { }
        }
        // CUSTOM은 다른 플러그인이 직접 정한 회복량이라 늘리지 않는다
        if (living instanceof Player && event.getRegainReason() != RegainReason.CUSTOM) amount *= service.maxHealth(living) / 20;
        event.setAmount(amount);
    }
}
