package org.Economy.utilityCore.Listener;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Color;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

public class OreScannerListener implements Listener {

    private final HashMap<String, Long> cooldowns = new HashMap<>();

    @EventHandler
    public void onScan(PlayerInteractEvent event) {
        // 왼손(보조장비) 클릭 무시
        if (event.getHand() == EquipmentSlot.OFF_HAND) return;

        // 우클릭 확인
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        if (item == null || !item.hasItemMeta() || !item.getItemMeta().hasDisplayName()) return;

        String itemName = item.getItemMeta().getDisplayName();
        Material targetOre = null;
        Color particleColor = Color.WHITE;
        long times = 0;

        // 광물 인식 및 설정
        if (itemName.contains("다이아몬드 탐지기")) {
            targetOre = Material.DIAMOND_ORE; particleColor = Color.AQUA; times = 60000;
        } else if (itemName.contains("금 탐지기")) {
            targetOre = Material.GOLD_ORE; particleColor = Color.YELLOW; times = 30000;
        } else if (itemName.contains("철 탐지기")) {
            targetOre = Material.IRON_ORE; particleColor = Color.GRAY; times = 30000;
        } else if (itemName.contains("석탄 탐지기")) {
            targetOre = Material.COAL_ORE; particleColor = Color.BLACK; times = 3000;
        } else if (itemName.contains("구리 탐지기")) {
            targetOre = Material.COPPER_ORE; particleColor = Color.ORANGE; times = 3000;
        } else if (itemName.contains("레드스톤 탐지기")) {
            targetOre = Material.REDSTONE_ORE; particleColor = Color.RED; times = 3000;
        } else if (itemName.contains("청금석 탐지기")) {
            targetOre = Material.LAPIS_ORE; particleColor = Color.BLUE; times = 3000;
        } else if (itemName.contains("고대잔해 탐지기")) {
            targetOre = Material.ANCIENT_DEBRIS; particleColor = Color.PURPLE; times = 120000;
        }

        if (targetOre == null) return;

        String cooldownKey = player.getUniqueId() + "_" + targetOre.name();
        long currentTime = System.currentTimeMillis();

        // 쿨타임 체크
        if (cooldowns.containsKey(cooldownKey)) {
            long passedTime = currentTime - cooldowns.get(cooldownKey);
            if (passedTime < times) {
                long timeLeft = (times - passedTime) / 1000;
                player.sendMessage("§c탐지기를 충전 중입니다... (" + timeLeft + "초 남음)");
                return;
            }
        }

        int radius = 10;
        Location playerLoc = player.getLocation();

        // 🌟 발견한 모든 광물의 좌표를 저장할 리스트 생성
        List<Location> foundOres = new ArrayList<>();

        for (int x = -radius; x <= radius; x++) {
            for (int y = -radius; y <= radius; y++) {
                for (int z = -radius; z <= radius; z++) {
                    Location checkLoc = playerLoc.clone().add(x, y, z);
                    Material blockType = checkLoc.getBlock().getType();

                    if (blockType == targetOre || blockType.name().equals("DEEPSLATE_" + targetOre.name())) {
                        foundOres.add(checkLoc); // 광물을 찾을 때마다 리스트에 추가
                    }
                }
            }
        }

        // 🌟 리스트에 광물이 1개 이상 들어있다면
        if (!foundOres.isEmpty()) {

            // 플레이어와의 거리가 가까운 순서대로 정렬(Sort)
            foundOres.sort(Comparator.comparingDouble(loc -> playerLoc.distance(loc)));

            // 발견한 광물 갯수와 3 중 더 작은 값을 선택 (주변에 2개밖에 없으면 2개만 띄우기 위함)
            int maxDetect = Math.min(3, foundOres.size());

            player.sendMessage("§a주변에서 " + maxDetect + "개의 광물을 발견했습니다!");
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);

            // 가장 가까운 최대 3개의 광물에 각각 레이저 발사
            for (int i = 0; i < maxDetect; i++) {
                Location oreLoc = foundOres.get(i);
                drawLaser(player.getEyeLocation(), oreLoc.add(0.5, 0.5, 0.5), particleColor);
            }

            // 성공 시에만 쿨타임 적용
            cooldowns.put(cooldownKey, System.currentTimeMillis());

        } else {
            // 발견하지 못했을 때
            player.sendMessage("§c주변 " + radius + "칸 이내에 해당 광물이 없습니다.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0f, 0.5f);
        }
    }

    // 🌟 1.21.1 호환 + 5초 유지 레이저 스케줄러
    private void drawLaser(Location start, Location end, Color color) {
        Vector direction = end.toVector().subtract(start.toVector());
        double distance = direction.length();
        direction.normalize().multiply(0.5);
        Particle.DustOptions dustOptions = new Particle.DustOptions(color, 1.2F);

        Plugin plugin = JavaPlugin.getProvidingPlugin(OreScannerListener.class);

        new BukkitRunnable() {
            int timePassed = 0;

            @Override
            public void run() {
                if (timePassed >= 100) { // 100틱(5초) 후 종료
                    this.cancel();
                    return;
                }

                Location current = start.clone();
                for (double d = 0; d < distance; d += 0.5) {
                    current.getWorld().spawnParticle(Particle.DUST, current, 1, 0, 0, 0, 0, dustOptions);
                    current.add(direction);
                }

                timePassed += 5; // 5틱(0.25초) 간격 증가
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }
}