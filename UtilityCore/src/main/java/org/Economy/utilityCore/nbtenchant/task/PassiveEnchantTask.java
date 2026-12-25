package org.Economy.utilityCore.nbtenchant.task;

import org.bukkit.Bukkit;
import org.bukkit.Particle;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.Economy.utilityCore.nbtenchant.manager.EnchantManager;
import org.Economy.utilityCore.nbtenchant.manager.EnchantValue;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Mob;
import org.bukkit.util.Vector;

public class PassiveEnchantTask implements Runnable {

    private final EnchantManager manager;

    public PassiveEnchantTask(EnchantManager manager, JavaPlugin plugin) {
        this.manager = manager;
    }

    private int getMaxAgeForBlock(String blockKey) {
        if (blockKey.contains("tomato") ||  blockKey.contains("rice")) return 3;
        if (blockKey.contains("onion")) return 7;
        if (blockKey.contains("grape_bush")) return 3;
        if (blockKey.equals("vinery:grapevine_stem")) return 4;
        return 7;
    }

    @Override
    public void run() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerInventory inv = player.getInventory();
            ItemStack[] armors = inv.getArmorContents();
            ItemStack mainHand = inv.getItemInMainHand();

            boolean hasNightVision = false;
            int maxJumpLevel = 0;
            int maxWaterBlessingLevel = 0;

            int farmingLevel = manager.getEnchantLevel(mainHand, "농사의축복");
            int godFarmLevel = manager.getEnchantLevel(mainHand, "신의축복[농사]");

            int maxMagnetLevel = 0;
            boolean hasCamouflage = false;

            for (ItemStack armor : armors) {
                if (armor == null || armor.getType().isAir()) continue;

                if (manager.getEnchantLevel(armor, "올빼미의눈") > 0) hasNightVision = true;

                int jumpLvl = manager.getEnchantLevel(armor, "도약");
                if (jumpLvl > maxJumpLevel) maxJumpLevel = jumpLvl;

                int waterLvl = manager.getEnchantLevel(armor, "물의축복");
                if (waterLvl > maxWaterBlessingLevel) maxWaterBlessingLevel = waterLvl;

                farmingLevel += manager.getEnchantLevel(armor, "농사의축복");
                godFarmLevel += manager.getEnchantLevel(armor, "신의축복[농사]");

                int magnetLvl = manager.getEnchantLevel(armor, "자석");
                if (magnetLvl > maxMagnetLevel) maxMagnetLevel = magnetLvl;

                if (manager.getEnchantLevel(armor, "바다의위장술") > 0) hasCamouflage = true;
            }

            int totalFarmingBlessing = farmingLevel + godFarmLevel * 2;

            if (hasNightVision) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, 240, 0, false, false, false));
            }
            if (maxJumpLevel > 0) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 40, maxJumpLevel - 1, false, false, false));
            }
            if (maxWaterBlessingLevel > 0 && player.isInWater()) {
                player.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, 40, 0, false, false, false));
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 40, maxWaterBlessingLevel - 1, false, false, false));
            }

            //  자석
            if (maxMagnetLevel > 0) {
                double radius = maxMagnetLevel * manager.getValue(EnchantValue.MAGNET);
                for (org.bukkit.entity.Entity entity : player.getNearbyEntities(radius, radius, radius)) {
                    if (entity instanceof Item itemEntity) {
                        if (itemEntity.getPickupDelay() > 10) continue;
                        // 주인이 정해진 전리품은 주인만 끌어온다 (RpgMob)
                        if (itemEntity.getOwner() != null && !itemEntity.getOwner().equals(player.getUniqueId())) continue;

                        itemEntity.setVelocity(new Vector(0, 0, 0));
                        itemEntity.teleport(player.getLocation());
                        itemEntity.setPickupDelay(0);
                    }
                }
            }

            if (hasCamouflage) {
                boolean isNearWater = false;
                org.bukkit.Location pLoc = player.getLocation();
                for (int x = -2; x <= 2; x++) {
                    for (int y = -1; y <= 1; y++) {
                        for (int z = -2; z <= 2; z++) {
                            if (pLoc.clone().add(x, y, z).getBlock().getType() == Material.WATER) {
                                isNearWater = true;
                                break;
                            }
                        }
                        if (isNearWater) break;
                    }
                    if (isNearWater) break;
                }

                if (isNearWater) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 40, 0, false, false, false));
                    for (org.bukkit.entity.Entity entity : player.getNearbyEntities(30.0, 30.0, 30.0)) {
                        if (entity instanceof Mob mob) {
                            if (mob.getTarget() != null && mob.getTarget().equals(player)) {
                                mob.setTarget(null);
                            }
                        }
                    }
                }
            }

            if (totalFarmingBlessing > 0) {
                int size = totalFarmingBlessing + 2;
                int lower = -(size / 2);
                int upper = size - 1 + lower;

                Block center = player.getLocation().getBlock();

                for (int x = lower; x <= upper; x++) {
                    for (int y = -2; y <= 2; y++) {
                        for (int z = lower; z <= upper; z++) {
                            Block b = center.getRelative(x, y, z);

                            if (Math.random() < 0.06) {
                                String blockDataStr = b.getBlockData().getAsString();
                                String blockKey = b.getType().getKey().toString();

                                if (blockKey.equals("vinery:grapevine_pot")) {
                                    continue;
                                }

                                if (b.getBlockData() instanceof Ageable ageable) {
                                    // 기본 마인크래프트 작물 처리
                                    if (ageable.getAge() < ageable.getMaximumAge()) {
                                        ageable.setAge(ageable.getAge() + 1);
                                        b.setBlockData(ageable);
                                        b.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, b.getLocation().add(0.5, 0.5, 0.5), 1, 0.2, 0.2, 0.2, 0);
                                    }
                                }
                                else if (blockDataStr.contains("age=")) {
                                    // 모드 작물(커스텀 나이) 처리
                                    try {
                                        int currentAge = Integer.parseInt(blockDataStr.split("age=")[1].split("[,|\\]]")[0]);
                                        int maxAge = getMaxAgeForBlock(blockKey);

                                        if (currentAge < maxAge) {
                                            String newDataStr = blockDataStr.replaceFirst("age=\\d+", "age=" + (currentAge + 1));
                                            b.setBlockData(org.bukkit.Bukkit.createBlockData(newDataStr));
                                            b.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, b.getLocation().add(0.5, 0.5, 0.5), 1, 0.2, 0.2, 0.2, 0);
                                        }
                                    } catch (Exception ignored) {}
                                }
                                else if (b.getType() == Material.SUGAR_CANE) {
                                    // 사탕수수는 Ageable도 아니고 age= 속성도 없어서 위 두 분기로 감지 불가.
                                    // 기둥 맨 위 블록(윗칸이 비어있는 블록)만 통과하며, 최대 높이 3까지 한 칸씩 성장시킴
                                    Block above = b.getRelative(0, 1, 0);
                                    if (above.getType().isAir()) {
                                        int height = 1;
                                        Block below = b.getRelative(0, -1, 0);
                                        while (below.getType() == Material.SUGAR_CANE) {
                                            height++;
                                            below = below.getRelative(0, -1, 0);
                                        }
                                        if (height < 3) {
                                            above.setType(Material.SUGAR_CANE);
                                            b.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, above.getLocation().add(0.5, 0.5, 0.5), 1, 0.2, 0.2, 0.2, 0);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}