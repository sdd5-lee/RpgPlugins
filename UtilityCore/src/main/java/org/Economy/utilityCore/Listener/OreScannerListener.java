package org.Economy.utilityCore.Listener;

import org.Economy.utilityCore.UtilitySettings;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** 광물 탐지기. RPG 서버에서는 꺼 두고, 설정으로 켤 수 있다. */
public final class OreScannerListener implements Listener {

    private static final NamespacedKey KEY = new NamespacedKey("utilitycore", "ore_scanner");
    private static final int RADIUS = 10;
    private static final int MAX_SHOWN = 3;

    /** 탐지기마다 찾는 광물. */
    public enum Ore {
        DIAMOND("다이아몬드", Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, Color.AQUA, 60),
        GOLD("금", Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE, Color.YELLOW, 30),
        IRON("철", Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE, Color.GRAY, 30),
        COAL("석탄", Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE, Color.BLACK, 3),
        COPPER("구리", Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE, Color.ORANGE, 3),
        REDSTONE("레드스톤", Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE, Color.RED, 3),
        LAPIS("청금석", Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE, Color.BLUE, 3),
        ANCIENT_DEBRIS("고대잔해", Material.ANCIENT_DEBRIS, Material.ANCIENT_DEBRIS, Color.PURPLE, 120);

        private final String label;
        private final Material block;
        private final Material deepBlock;
        private final Color color;
        private final int cooldownSeconds;

        Ore(String label, Material block, Material deepBlock, Color color, int cooldownSeconds) {
            this.label = label;
            this.block = block;
            this.deepBlock = deepBlock;
            this.color = color;
            this.cooldownSeconds = cooldownSeconds;
        }

        /** 없는 이름이면 null. */
        public static Ore find(String label) {
            return Arrays.stream(values()).filter(ore -> ore.label.equals(label)).findFirst().orElse(null);
        }

        public static String labels() {
            return Arrays.stream(values()).map(ore -> ore.label).collect(Collectors.joining(", "));
        }
    }

    private record Use(UUID player, Ore ore) {
    }

    private final Plugin plugin;
    private final UtilitySettings settings;
    /** 다시 쓸 수 있는 시각. */
    private final Map<Use, Long> cooldowns = new HashMap<>();

    public OreScannerListener(Plugin plugin, UtilitySettings settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    public static ItemStack createScanner(Ore ore, int amount) {
        ItemStack item = new ItemStack(Material.BLAZE_ROD, amount);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName("§f" + ore.label + " 탐지기");
        meta.setLore(List.of("§7우클릭 시 주변 " + RADIUS + "칸 이내의", "§7가까운 " + ore.label + " 광물을 탐지합니다."));
        meta.getPersistentDataContainer().set(KEY, PersistentDataType.STRING, ore.name());
        item.setItemMeta(meta);
        return item;
    }

    /** 탐지기가 아니면 null. */
    private static Ore oreOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String name = item.getItemMeta().getPersistentDataContainer().get(KEY, PersistentDataType.STRING);
        return Arrays.stream(Ore.values()).filter(ore -> ore.name().equals(name)).findFirst().orElse(null);
    }

    // 허공 클릭은 처음부터 취소된 상태로 들어오므로 ignoreCancelled를 쓰지 않는다
    @EventHandler
    public void onScan(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.useItemInHand() == Event.Result.DENY) return;
        Ore ore = oreOf(event.getItem());
        if (ore == null) return;

        Player player = event.getPlayer();
        if (!settings.isScannerEnabled()) {
            player.sendMessage("§c이 서버에서는 광물 탐지기를 쓸 수 없습니다.");
            return;
        }
        Use use = new Use(player.getUniqueId(), ore);
        long now = System.currentTimeMillis();
        long left = cooldowns.getOrDefault(use, 0L) - now;
        if (left > 0) {
            player.sendMessage("§c탐지기를 충전 중입니다... (" + (left + 999) / 1000 + "초 남음)");
            return;
        }

        Location eye = player.getEyeLocation();
        List<Location> found = findOres(player.getLocation(), ore);
        if (found.isEmpty()) {
            player.sendMessage("§c주변 " + RADIUS + "칸 이내에 해당 광물이 없습니다.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0f, 0.5f);
            return;
        }
        cooldowns.put(use, now + ore.cooldownSeconds * 1000L);
        found.sort(Comparator.comparingDouble(eye::distanceSquared));
        List<Location> shown = found.subList(0, Math.min(MAX_SHOWN, found.size()));
        player.sendMessage("§a주변에서 " + shown.size() + "개의 광물을 발견했습니다!");
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
        shown.forEach(target -> drawLaser(eye, target, ore.color));
    }

    /** 찾은 블록의 가운데. */
    private static List<Location> findOres(Location center, Ore ore) {
        List<Location> found = new ArrayList<>();
        Block middle = center.getBlock();
        for (int x = -RADIUS; x <= RADIUS; x++) {
            for (int y = -RADIUS; y <= RADIUS; y++) {
                for (int z = -RADIUS; z <= RADIUS; z++) {
                    Block block = middle.getRelative(x, y, z);
                    Material type = block.getType();
                    if (type == ore.block || type == ore.deepBlock) found.add(block.getLocation().add(0.5, 0.5, 0.5));
                }
            }
        }
        return found;
    }

    /** 5초 동안 보이는 선. */
    private void drawLaser(Location start, Location end, Color color) {
        Vector direction = end.toVector().subtract(start.toVector());
        double distance = direction.length();
        direction.normalize().multiply(0.5);
        Particle.DustOptions dustOptions = new Particle.DustOptions(color, 1.2F);

        new BukkitRunnable() {
            int timePassed = 0;

            @Override
            public void run() {
                if (timePassed >= 100) {
                    this.cancel();
                    return;
                }

                Location current = start.clone();
                for (double d = 0; d < distance; d += 0.5) {
                    current.getWorld().spawnParticle(Particle.DUST, current, 1, 0, 0, 0, 0, dustOptions);
                    current.add(direction);
                }

                timePassed += 5;
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }
}
