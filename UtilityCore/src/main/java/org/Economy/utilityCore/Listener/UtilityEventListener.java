package org.Economy.utilityCore.Listener;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.function.Predicate;

public class UtilityEventListener implements Listener {

    private final JavaPlugin plugin;
    private final NamespacedKey protectKey;
    private final NamespacedKey returnKey;
    /** 보스전처럼 이동이 금지된 때를 알려 준다. RpgStat이 없으면 항상 이동할 수 있다. */
    private final Predicate<Player> canTravel;

    public UtilityEventListener(JavaPlugin plugin, Predicate<Player> canTravel) {
        this.canTravel = canTravel;
        this.plugin = plugin;
        this.protectKey = new NamespacedKey(plugin, "protect_ticket");
        this.returnKey = new NamespacedKey(plugin, "return_ticket");
    }

    // ==========================================
    // 🌟 1. 인벤토리 보호권 로직 (사망 시)
    // ==========================================
    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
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
        if (!plugin.getConfig().getBoolean("spawn.enabled", true)) {
            return;
        }

        Player player = event.getPlayer();
        if (plugin.getConfig().contains("spawn.world")) {
            String worldName = plugin.getConfig().getString("spawn.world");
            World world = org.bukkit.Bukkit.getWorld(worldName);

            if (world != null) {
                double x = plugin.getConfig().getDouble("spawn.x");
                double y = plugin.getConfig().getDouble("spawn.y");
                double z = plugin.getConfig().getDouble("spawn.z");
                float yaw = (float) plugin.getConfig().getDouble("spawn.yaw");
                float pitch = (float) plugin.getConfig().getDouble("spawn.pitch");

                Location spawnLoc = new Location(world, x, y, z, yaw, pitch);
                event.setRespawnLocation(spawnLoc);
            }
        }
        player.sendMessage("§c[!] §f쓰러진 당신을 누군가 병원으로 이송했습니다.");
    }

    // ==========================================
    // 🌀 3. 귀환권 우클릭 사용 로직
    // ==========================================
    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();

        // 양손 이벤트 중복 발생을 막기 위해 주 사용 손(Main Hand)일 때만 작동
        if (event.getHand() != EquipmentSlot.HAND) return;

        // 허공이나 블록을 우클릭 했을 때
        if (event.getAction() == Action.RIGHT_CLICK_AIR || event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            ItemStack item = player.getInventory().getItemInMainHand();

            if (item != null && item.hasItemMeta()) {
                if (item.getItemMeta().getPersistentDataContainer().has(returnKey, org.bukkit.persistence.PersistentDataType.STRING)) {
                    event.setCancelled(true); // 블록 설치나 상호작용 등 기본 이벤트 취소

                    if (!canTravel.test(player)) {
                        player.sendMessage("§c[보스전] 지금은 이동할 수 없습니다.");
                        return;
                    }

                    // 좌표가 설정되어 있는지 확인
                    if (!plugin.getConfig().contains("return_spawn.world")) {
                        player.sendMessage("§c[!] 아직 귀환 좌표가 설정되지 않았습니다. 관리자에게 문의하세요.");
                        return;
                    }

                    String worldName = plugin.getConfig().getString("return_spawn.world");
                    World world = org.bukkit.Bukkit.getWorld(worldName);

                    if (world == null) {
                        player.sendMessage("§c[!] 귀환할 월드를 찾을 수 없습니다.");
                        return;
                    }

                    double x = plugin.getConfig().getDouble("return_spawn.x");
                    double y = plugin.getConfig().getDouble("return_spawn.y");
                    double z = plugin.getConfig().getDouble("return_spawn.z");
                    float yaw = (float) plugin.getConfig().getDouble("return_spawn.yaw");
                    float pitch = (float) plugin.getConfig().getDouble("return_spawn.pitch");

                    Location returnLoc = new Location(world, x, y, z, yaw, pitch);

                    // 텔레포트 진행 및 아이템 소모
                    item.setAmount(item.getAmount() - 1);
                    player.teleport(returnLoc);

                    // 귀환 성공 메시지 및 엔더맨 텔레포트 사운드 재생
                    player.sendMessage("§b[🌀] §f지정된 장소로 무사히 귀환했습니다!");
                    player.getWorld().playSound(player.getLocation(), org.bukkit.Sound.ENTITY_ENDERMAN_TELEPORT, 1.0f, 1.0f);
                }
            }
        }
    }
}