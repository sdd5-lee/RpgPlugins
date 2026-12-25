package org.Economy.utilityCore.Listener;

import org.Economy.utilityCore.UtilitySettings;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

public class UtilityEventListener implements Listener {

    private final UtilitySettings settings;
    private final NamespacedKey protectKey;

    public UtilityEventListener(JavaPlugin plugin, UtilitySettings settings) {
        this.settings = settings;
        this.protectKey = new NamespacedKey(plugin, "protect_ticket");
    }

    // ==========================================
    // 🌟 1. 인벤토리 보호권 로직 (사망 시)
    // ==========================================
    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        // 인벤토리 세이브가 켜져 있으면 쓸 필요가 없다. RpgCore가 먼저(LOWEST) 정한다
        if (event.getKeepInventory()) return;
        Player player = event.getEntity();
        boolean hasProtectTicket = false;

        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.hasItemMeta()) {
                if (item.getItemMeta().getPersistentDataContainer().has(protectKey, org.bukkit.persistence.PersistentDataType.STRING)) {
                    item.setAmount(item.getAmount() - 1);
                    hasProtectTicket = true;
                    break;
                }
            }
        }

        if (hasProtectTicket) {
            event.setKeepInventory(true);
            event.setKeepLevel(true);
            event.getDrops().clear();
            event.setDroppedExp(0);

            player.sendMessage("§e[✨] §f인벤토리 보호권을 소모하여 아이템과 경험치를 안전하게 지켰습니다!");
            player.getWorld().playSound(player.getLocation(), org.bukkit.Sound.ITEM_TOTEM_USE, 1.0f, 1.0f);
        }
    }

    // ==========================================
    // 🏥 2. 특정 좌표 부활 로직 (부활 시)
    // ==========================================
    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        // 고정 부활이 꺼져 있으면(미니게임 등) 바닐라 부활 로직을 그대로 둔다.
        if (!settings.isRespawnEnabled()) {
            return;
        }

        Location respawn = settings.getRespawn();
        if (respawn != null) event.setRespawnLocation(respawn);
    }
}
