package org.Economy.utilityCore.Listener;

import org.Economy.utilityCore.ItemGiver;
import org.Economy.utilityCore.UtilitySettings;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/** 귀환권. 정한 시간 동안 다치지 않으면 정한 곳으로 이동한다. 이동했을 때만 한 장이 사라진다. */
public final class ReturnTicketListener implements Listener {

    private static final NamespacedKey KEY = new NamespacedKey("utilitycore", "return_ticket");
    private static final int SECOND = 20;

    private static final class Cast {
        private int secondsLeft;
        private BukkitTask task;
    }

    private final Plugin plugin;
    private final UtilitySettings settings;
    /** 보스전처럼 이동이 금지된 때를 알려 준다. RpgStat이 없으면 항상 이동할 수 있다. */
    private final Predicate<Player> canTravel;
    private final Map<UUID, Cast> casts = new HashMap<>();

    public ReturnTicketListener(Plugin plugin, UtilitySettings settings, Predicate<Player> canTravel) {
        this.plugin = plugin;
        this.settings = settings;
        this.canTravel = canTravel;
    }

    public static ItemStack createTicket(int amount) {
        ItemStack item = new ItemStack(Material.PAPER, amount);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§b[🌀] 귀환권");
        meta.setLore(List.of(
                "§7우클릭 시 지정된 귀환 장소로 이동합니다.",
                "§7이동하기 전에 다치면 취소됩니다.",
                "§7이동하면 1장이 소모됩니다."));
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, "true");
        item.setItemMeta(meta);
        return item;
    }

    private static boolean isTicket(ItemStack item) {
        return item != null && item.hasItemMeta() && item.getItemMeta().getPersistentDataContainer().has(KEY, PersistentDataType.STRING);
    }

    // 허공 클릭은 처음부터 취소된 상태로 들어오므로 ignoreCancelled를 쓰지 않는다
    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.useItemInHand() == Event.Result.DENY || !isTicket(event.getItem())) return;
        event.setCancelled(true); // 누른 블록이 열리지 않게 한다

        Player player = event.getPlayer();
        Cast running = casts.get(player.getUniqueId());
        if (running != null) {
            player.sendMessage("§b[🌀] §f이미 귀환하는 중입니다. " + running.secondsLeft + "초 남았습니다.");
            return;
        }
        if (findPlace(player) == null) return;
        int seconds = settings.getReturnSeconds();
        if (seconds == 0) travel(player);
        else start(player, seconds);
    }

    private void start(Player player, int seconds) {
        Cast cast = new Cast();
        cast.secondsLeft = seconds;
        cast.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(player, cast), SECOND, SECOND);
        casts.put(player.getUniqueId(), cast);
        player.sendMessage("§b[🌀] §f" + seconds + "초 뒤에 귀환합니다. 그동안 다치면 취소됩니다.");
        showCasting(player);
    }

    private void tick(Player player, Cast cast) {
        cast.secondsLeft--;
        if (cast.secondsLeft > 0) {
            showCasting(player);
            return;
        }
        stop(player);
        travel(player);
    }

    private static void showCasting(Player player) {
        player.getWorld().spawnParticle(Particle.PORTAL, player.getLocation().add(0, 1, 0), 40, 0.4, 0.8, 0.4);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.6f, 1.2f);
    }

    /** @return 하던 귀환이 있었으면 true */
    private boolean stop(Player player) {
        Cast cast = casts.remove(player.getUniqueId());
        if (cast == null) return false;
        cast.task.cancel();
        return true;
    }

    /** 도착할 곳. 지금 갈 수 없으면 이유를 알리고 null. */
    private Location findPlace(Player player) {
        if (!canTravel.test(player)) {
            player.sendMessage("§c[보스전] 지금은 이동할 수 없습니다.");
            return null;
        }
        if (!settings.hasReturnPlace()) {
            player.sendMessage("§c[!] 아직 귀환 좌표가 설정되지 않았습니다. 관리자에게 문의하세요.");
            return null;
        }
        Location place = settings.getReturnPlace();
        if (place == null) player.sendMessage("§c[!] 귀환할 월드를 찾을 수 없습니다.");
        return place;
    }

    private void travel(Player player) {
        Location place = findPlace(player); // 시전하는 동안 보스전이 시작됐을 수 있다
        if (place == null) return;
        if (!takeTicket(player.getInventory())) {
            player.sendMessage("§c[!] 귀환권이 없어서 귀환하지 못했습니다.");
            return;
        }
        if (!player.teleport(place)) {
            ItemGiver.give(player, createTicket(1), "귀환권");
            player.sendMessage("§c[!] 지금은 이동할 수 없습니다.");
            return;
        }
        player.sendMessage("§b[🌀] §f지정된 장소로 무사히 귀환했습니다!");
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f);
    }

    /** 시전하는 동안 다른 칸으로 옮겼을 수 있으므로 인벤토리 전체에서 찾는다. */
    private static boolean takeTicket(PlayerInventory inventory) {
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (!isTicket(item)) continue;
            item.setAmount(item.getAmount() - 1);
            inventory.setItem(slot, item.getAmount() == 0 ? null : item);
            return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getDamage() > 0 && event.getEntity() instanceof Player player && stop(player)) {
            player.sendMessage("§c[!] 다쳐서 귀환이 취소되었습니다.");
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        stop(event.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        stop(event.getPlayer());
    }
}
