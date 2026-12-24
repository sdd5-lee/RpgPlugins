package org.Economy.utilityCore.nbtenchant.listener;

import org.Economy.utilityCore.nbtenchant.manager.EnchantManager;
import org.farmPlugin.jobs.api.IFarmerPassiveProvider;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class EnchantListener implements Listener {

    private final EnchantManager manager;
    private final JavaPlugin plugin;
    private final Random random = new Random();

    private final Set<Block> hammerGuard = new HashSet<>();
    private final Set<Block> lumberGuard = new HashSet<>();
    private final Set<Block> scytheGuard = new HashSet<>();
    private final Set<Block> scytheInteractGuard = new HashSet<>();

    private final Map<Location, Player> activeBreaks = new ConcurrentHashMap<>();

    private final Map<Material, Material> smeltCache = new HashMap<>();
    private final Set<Block> veinGuard = new HashSet<>();
    private final Set<Block> natureCycleGuard = new HashSet<>();
    private final Map<UUID, Long> hasteCooldowns = new HashMap<>();

    private final Set<UUID> resonanceProcessing = new HashSet<>();

    public EnchantListener(EnchantManager manager, JavaPlugin plugin) {
        this.manager = manager;
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> manager.refreshPlayer(event.getPlayer()), 5L);
    }

    @EventHandler
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player damager)) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        ItemStack weapon = damager.getInventory().getItemInMainHand();
        if (weapon.getType().isAir()) return;

        int lifeStealLevel = manager.getEnchantLevel(weapon, "흡혈");
        int executeLevel = manager.getEnchantLevel(weapon, "처형");
        int weaknessLevel = manager.getEnchantLevel(weapon, "쇠약");
        int frostLevel = manager.getEnchantLevel(weapon, "서리일격");

        double damage = event.getFinalDamage();
        if (lifeStealLevel > 0) {
            double healAmount = damage * (0.1 * lifeStealLevel);
            double newHealth = Math.min(damager.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue(), damager.getHealth() + healAmount);
            damager.setHealth(newHealth);
            damager.playSound(damager.getLocation(), Sound.ENTITY_WITCH_DRINK, 0.5f, 2.0f);
        }
        if (weaknessLevel > 0) target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 100, weaknessLevel - 1));
        if (frostLevel > 0) target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, frostLevel - 1));
        if (executeLevel > 0) {
            double maxHealth = target.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
            if ((target.getHealth() - damage) <= (maxHealth * 0.15)) {

                target.getWorld().spawnParticle(Particle.SOUL, target.getLocation().add(0, 1, 0), 30, 0.5, 0.5, 0.5, 0.1);
                target.getWorld().playSound(target.getLocation(), Sound.ENTITY_WITHER_BREAK_BLOCK, 1.0f, 1.5f);

                double newHealth = target.getHealth() - 100.0;

                if (newHealth <= 0) {
                    target.setHealth(0.01);
                } else {
                    target.setHealth(newHealth);
                }
            }
        }
        int resonanceLevel = manager.getEnchantLevel(weapon, "공명");
        if (resonanceLevel > 0 && resonanceProcessing.add(damager.getUniqueId())) {
            try {
                double trueDamage = resonanceLevel == 1 ? damage % 0.5 : (resonanceLevel == 2 ? damage % 0.75 : damage);
                for (Entity nearby : target.getWorld().getNearbyEntities(target.getLocation(), 5.0, 5.0, 5.0)) {
                    if (nearby instanceof LivingEntity living && !nearby.equals(damager) && !nearby.equals(target)) {
                        living.damage(trueDamage, damager);
                    }
                }
                target.getWorld().spawnParticle(Particle.SOUL, target.getLocation().add(0, 1, 0), 1);
            } finally {
                resonanceProcessing.remove(damager.getUniqueId());
            }
        }
    }

    @EventHandler
    public void onEntityDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.getKiller() == null) return;
        Player killer = entity.getKiller();
        ItemStack weapon = killer.getInventory().getItemInMainHand();

        int greedLevel = manager.getEnchantLevel(weapon, "탐욕의일격");
        int advLootingLevel = manager.getEnchantLevel(weapon, "상위약탈");
        int slaughterLevel = manager.getEnchantLevel(weapon, "학살");

        // PlayerDeathEvent도 이 리스너로 들어온다. 플레이어가 떨어뜨린 장비는 늘리지 않는다.
        boolean canMultiplyDrops = !(entity instanceof Player);

        if (canMultiplyDrops && advLootingLevel > 0) {
            for (ItemStack drop : event.getDrops()) {
                if (drop == null || drop.getType().isAir()) continue;
                int bonus = random.nextInt(advLootingLevel + 1);
                if (bonus > 0) drop.setAmount(drop.getAmount() + bonus);
            }
        }
        if (canMultiplyDrops && greedLevel > 0 && random.nextDouble() < (greedLevel * 0.2)) {
            List<ItemStack> extraDrops = new ArrayList<>(event.getDrops());
            for (ItemStack drop : extraDrops) {
                entity.getWorld().dropItemNaturally(entity.getLocation(), drop.clone());
            }
            killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.2f);
        }
        if (slaughterLevel > 0) {
            killer.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 100, 0));
            if (slaughterLevel >= 2) killer.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 0));
            if (slaughterLevel >= 3) killer.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, 0));
            killer.playSound(killer.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.8f, 1.3f);
        }
        int guillotineLevel = manager.getEnchantLevel(weapon, "단두대");
        if (guillotineLevel > 0) {
            double chance = guillotineLevel == 1 ? 0.10 : (guillotineLevel == 2 ? 0.15 : 0.20);
            if (random.nextDouble() < chance) {
                Material skullMaterial = null;
                switch (entity.getType()) {
                    case ZOMBIE -> skullMaterial = Material.ZOMBIE_HEAD;
                    case SKELETON -> skullMaterial = Material.SKELETON_SKULL;
                    case CREEPER -> skullMaterial = Material.CREEPER_HEAD;
                    case WITHER_SKELETON -> skullMaterial = Material.WITHER_SKELETON_SKULL;
                    case PIGLIN -> skullMaterial = Material.PIGLIN_HEAD;
                    default -> {}
                }
                if (skullMaterial != null) {
                    entity.getWorld().dropItemNaturally(entity.getLocation(), new ItemStack(skullMaterial));
                }
            }
        }
    }

    @EventHandler
    public void onBowShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!(event.getProjectile() instanceof Arrow arrow)) return;
        ItemStack bow = event.getBow();
        if (bow == null) return;

        int explosiveLevel = manager.getEnchantLevel(bow, "폭발화살");
        int sniperLevel = manager.getEnchantLevel(bow, "저격수");
        int advPowerLevel = manager.getEnchantLevel(bow, "상위힘");

        if (advPowerLevel > 0) {
            int vanillaPower = bow.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.POWER);
            int effectivePower = vanillaPower + (advPowerLevel * 2);

            float totalBonus = effectivePower > 0 ? (effectivePower * 0.5f + 0.5f) : 0f;
            float vanillaAlreadyApplied = vanillaPower > 0 ? (vanillaPower * 0.5f + 0.5f) : 0f;
            double extraBonus = totalBonus - vanillaAlreadyApplied;

            if (extraBonus > 0) {
                arrow.setMetadata("adv_power_bonus", new FixedMetadataValue(plugin, extraBonus));
            }
        }
        if (sniperLevel > 0) {
            arrow.setGravity(false);
            arrow.setVelocity(arrow.getVelocity().multiply(2.0));
            arrow.setCritical(true);
            arrow.getWorld().playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.0f, 2.0f);
        }

        if (explosiveLevel > 0) {
            arrow.setMetadata("explosive_level", new FixedMetadataValue(plugin, explosiveLevel));
        }
        if (manager.getEnchantLevel(bow, "화살의창조자") > 0) {
            ItemStack consumable = event.getConsumable();
            if (consumable != null && !consumable.getType().isAir()) {
                ItemStack refundArrow = consumable.clone();
                refundArrow.setAmount(1);
                org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    player.getInventory().addItem(refundArrow);
                }, 1L);
            }
        }
    }

    @EventHandler
    public void onArrowDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow arrow)) return;
        if (arrow.hasMetadata("adv_power_bonus")) {
            double bonus = arrow.getMetadata("adv_power_bonus").get(0).asDouble();
            event.setDamage(event.getDamage() + bonus);
        }
    }

    @EventHandler
    public void onArrowHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow)) return;
        if (arrow.hasMetadata("explosive_level")) {
            int level = arrow.getMetadata("explosive_level").get(0).asInt();
            Location hitLoc = arrow.getLocation();

            double arrowDamage = arrow.getDamage() * arrow.getVelocity().length();
            double finalExplosionDamage = arrowDamage * (1.0 + (level * 0.5));

            hitLoc.getWorld().spawnParticle(Particle.EXPLOSION_EMITTER, hitLoc, 1);
            hitLoc.getWorld().playSound(hitLoc, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.0f);

            for (org.bukkit.entity.Entity nearby : hitLoc.getWorld().getNearbyEntities(hitLoc, 4.0, 4.0, 4.0)) {
                if (nearby instanceof LivingEntity living && !nearby.equals(arrow.getShooter())) {
                    living.damage(finalExplosionDamage, arrow.getShooter() instanceof org.bukkit.entity.Entity shooter ? shooter : null);
                }
            }
            arrow.remove();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (hammerGuard.contains(block) || lumberGuard.contains(block) || scytheGuard.contains(block) || veinGuard.contains(block) || natureCycleGuard.contains(block)) return;
        Player player = event.getPlayer();
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE) return;

        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool.getType().isAir()) return;

        Location loc = event.getBlock().getLocation();
        activeBreaks.put(loc, player);
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> activeBreaks.remove(loc), 2L);

        int hammerLevel = manager.getEnchantLevel(tool, "망치");
        int lumberjackLevel = manager.getEnchantLevel(tool, "벌목꾼");
        int natureCycleLevel = manager.getEnchantLevel(tool, "자연의순환");
        int scytheLevel = manager.getEnchantLevel(tool, "수확의낫");

        if (hammerLevel > 0 && isHammerTarget(block.getType())) {
            for (Block targetBlock : get3x3Blocks(player, block)) {
                if (targetBlock.equals(block) || !isHammerTarget(targetBlock.getType())) continue;
                triggerSubBlockBreak(targetBlock, player, tool, hammerGuard);
            }
        }
        if (lumberjackLevel > 0 && isLog(block)) {
            List<Block> logs = getConnectedBlocks(block, lumberjackLevel*15, true);
            for (Block log : logs) {
                if (log.equals(block)) continue;
                triggerSubBlockBreak(log, player, tool, lumberGuard);
            }
            if (natureCycleLevel > 0) {
                List<Block> leaves = getConnectedLeaves(logs, 100);
                for (Block leaf : leaves) {
                    triggerSubBlockBreak(leaf, player, tool, lumberGuard);
                }
            }
        }
        if (scytheLevel > 0 && isCrop(block)) {
            List<Block> crops = getCropsInRadius(block, scytheLevel);
            for (Block crop : crops) {
                if (crop.equals(block)) continue;
                tryApplyFarmerPassive(player, crop); // 낫으로 함께 수확되는 작물도 농부 패시브 대상에 포함
                harvestAndReplant(crop, player, tool);
            }
        }
        if (natureCycleLevel > 0 && isLeaf(block)) {
            List<Block> leaves = getConnectedLeaves(Collections.singletonList(block), 100);
            for (Block leaf : leaves) {
                if (leaf.equals(block)) continue;
                triggerSubBlockBreak(leaf, player, tool, natureCycleGuard);
            }
        }

        int veinLevel = manager.getEnchantLevel(tool, "광맥파괴");
        if (veinLevel > 0 && isVanillaOre(block.getType())) {
            List<Block> ores = getConnectedOres(block, 32);
            for (Block ore : ores) {
                if (ore.equals(block)) continue;
                triggerSubBlockBreak(ore, player, tool, veinGuard);
            }
        }

        int hasteLevel = manager.getEnchantLevel(tool, "성급한손놀림");
        if (hasteLevel > 0) {
            double chance = hasteLevel == 1 ? 0.10 : (hasteLevel == 2 ? 0.20 : 0.30);
            if (random.nextDouble() < chance) {
                long now = System.currentTimeMillis();
                if (now - hasteCooldowns.getOrDefault(player.getUniqueId(), 0L) >= 30000) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 200, 9));
                    hasteCooldowns.put(player.getUniqueId(), now);
                    player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.5f);
                }
            }
        }

        int cropBoneLevel = manager.getEnchantLevel(tool, "작물=뼈");
        if (cropBoneLevel > 0 && isFullyGrownCrop(block)) {
            double chance = cropBoneLevel == 1 ? 0.20 : (cropBoneLevel == 2 ? 0.30 : 0.40);
            if (random.nextDouble() < chance) {
                block.getWorld().dropItemNaturally(block.getLocation(), new ItemStack(Material.BONE_MEAL));
            }
        }
    }

    private List<Block> getConnectedOres(Block startBlock, int maxLimit) {
        List<Block> result = new ArrayList<>();
        Queue<Block> queue = new LinkedList<>();
        Set<Block> visited = new HashSet<>();
        Material targetType = startBlock.getType();
        queue.add(startBlock);
        visited.add(startBlock);

        while (!queue.isEmpty() && result.size() < maxLimit) {
            Block b = queue.poll();
            result.add(b);
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        Block adj = b.getRelative(x, y, z);
                        if (!visited.contains(adj) && adj.getType() == targetType) {
                            visited.add(adj);
                            queue.add(adj);
                        }
                    }
                }
            }
        }
        return result;
    }

    private boolean isVanillaOre(Material type) {
        String name = type.name();
        return name.contains("ORE") || name.equals("ANCIENT_DEBRIS");
    }

    // ==========================================
    // 🌟 [수정된 로직] 광물 & 벌목 스킬 통합 및 밸런스 조정
    // ==========================================
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        Item itemEntity = event.getEntity();
        Location loc = itemEntity.getLocation().getBlock().getLocation();
        Player breaker = activeBreaks.get(loc);

        if (breaker != null) {
            ItemStack drop = itemEntity.getItemStack();
            ItemStack tool = breaker.getInventory().getItemInMainHand();

            int originalAmount = drop.getAmount();
            int bonusAmount = 0; // 추가 지급량
            String dropName = drop.getType().name();

            boolean isOre = dropName.contains("RAW_");
            if (isOre) {
                // 일반 축복: 레벨당 15% 확률, 50% 추가 지급 (최소 1개 보장)
                int mineLevel = manager.getEnchantLevel(tool, "광맥의축복");
                if (mineLevel > 0 && random.nextDouble() < mineLevel * 0.15) {
                    bonusAmount += Math.max(1, originalAmount / 2);
                }

                // 신의 축복: 레벨당 15% 확률, 100% 추가 지급
                int godLevel = manager.getEnchantLevel(tool, "신의축복[광맥]");
                if (godLevel > 0 && random.nextDouble() < godLevel * 0.15) {
                    bonusAmount += originalAmount;
                }
            }

            // 🌳 2. 벌목 스킬 계산 (광맥과 동일한 확률/보상)
            boolean isTimber = dropName.contains("LOG") || dropName.contains("STEM");
            if (isTimber) {
                // 일반 축복: 레벨당 15% 확률, 50% 추가 지급 (최소 1개 보장)
                int timberLevel = manager.getEnchantLevel(tool, "벌목의축복");
                if (timberLevel > 0 && random.nextDouble() < timberLevel * 0.15) {
                    bonusAmount += Math.max(1, originalAmount / 2);
                }

                // 신의 축복: 레벨당 15% 확률, 100% 추가 지급
                int godTimberLevel = manager.getEnchantLevel(tool, "신의축복[벌목]");
                if (godTimberLevel > 0 && random.nextDouble() < godTimberLevel * 0.15) {
                    bonusAmount += originalAmount;
                }
            }

            // 🌟 3. 상위행운 (바닐라 행운이 있을 때만 단독 작동 금지!)
            int vanillaFortune = tool.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FORTUNE);
            int advFortuneLevel = manager.getEnchantLevel(tool, "상위행운");

            if (vanillaFortune > 0 && advFortuneLevel > 0) {
                // 🔥 버그 수정: 드롭된 아이템이 광물이나 작물(config.yml 기반)인지 동적 확인
                if (isValidFortuneTarget(drop.getType())) {
                    double chance = Math.min(1.0, advFortuneLevel * 0.2); // 레벨당 20%
                    if (random.nextDouble() < chance) {
                        bonusAmount += originalAmount;
                    }
                }
            }

            // 추가 보너스가 터졌을 경우에만 최종 합산해서 세팅
            if (bonusAmount > 0) {
                drop.setAmount(originalAmount + bonusAmount);
                breaker.playSound(loc, Sound.ENTITY_ITEM_PICKUP, 0.7f, 1.8f);
            }

            // 용광로의 손길
            if (manager.getEnchantLevel(tool, "용광로의손길") > 0) {
                Material smelted = getDynamicSmeltResult(drop.getType());
                if (smelted != null) {
                    drop.setType(smelted);
                    loc.getWorld().spawnParticle(Particle.FLAME, loc.clone().add(0.5, 0.5, 0.5), 5, 0.1, 0.1, 0.1, 0.05);
                }
            }
            itemEntity.setItemStack(drop);
        }
    }

    // ==========================================
    // 🔗 [소프트 의존성] 농부 직업 패시브 연동
    // ==========================================
    private void tryApplyFarmerPassive(Player player, Block block) {
        try {
            org.bukkit.plugin.RegisteredServiceProvider<IFarmerPassiveProvider> rsp =
                    org.bukkit.Bukkit.getServicesManager().getRegistration(IFarmerPassiveProvider.class);
            if (rsp == null) return;
            rsp.getProvider().applyFarmerPassive(player, block, block.getType().getKey().toString());
        } catch (Throwable ignored) {
        }
    }

    private String resolveCropItemId(String blockKey) {
        try {
            org.bukkit.plugin.RegisteredServiceProvider<IFarmerPassiveProvider> rsp =
                    org.bukkit.Bukkit.getServicesManager().getRegistration(IFarmerPassiveProvider.class);
            if (rsp != null) return rsp.getProvider().getCropItemId(blockKey);
        } catch (Throwable t) {
        }
        return blockKey;
    }

    private void triggerSubBlockBreak(Block targetBlock, Player player, ItemStack tool, Set<Block> guardSet) {
        guardSet.add(targetBlock);
        BlockBreakEvent childEvent = new BlockBreakEvent(targetBlock, player);
        org.bukkit.Bukkit.getPluginManager().callEvent(childEvent);

        if (!childEvent.isCancelled()) {
            Location loc = targetBlock.getLocation();
            activeBreaks.put(loc, player);
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> activeBreaks.remove(loc), 2L);
            targetBlock.breakNaturally(tool);
        }
        guardSet.remove(targetBlock);
    }

    @EventHandler(priority = EventPriority.LOWEST) // 다른 수확 모드보다 먼저 감지하도록 우선순위 최상단 배정!
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != EquipmentSlot.HAND) return;

        Block clickedBlock = event.getClickedBlock();
        if (clickedBlock == null) return;

        Player player = event.getPlayer();
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE) return;

        ItemStack tool = player.getInventory().getItemInMainHand();

        int cropBoneLevel = manager.getEnchantLevel(tool, "작물=뼈");
        if (cropBoneLevel > 0 && isFullyGrownCrop(clickedBlock)) {
            double chance = cropBoneLevel == 1 ? 0.20 : (cropBoneLevel == 2 ? 0.30 : 0.40);
            if (random.nextDouble() < chance) {
                clickedBlock.getWorld().dropItemNaturally(clickedBlock.getLocation(), new ItemStack(Material.BONE_MEAL));
            }
        }
        if (scytheInteractGuard.contains(clickedBlock)) return;

        int scytheLevel = manager.getEnchantLevel(tool, "수확의낫");
        if (scytheLevel > 0 && isFullyGrownCrop(clickedBlock)) {
            List<Block> crops = getCropsInRadius(clickedBlock, scytheLevel);
            for (Block crop : crops) {
                if (crop.equals(clickedBlock)) continue;
                if (isFullyGrownCrop(crop)) {
                    tryApplyFarmerPassive(player, crop);
                    harvestAndReplant(crop, player, tool);
                }
            }
        }
    }

    private void harvestAndReplant(Block block, Player player, ItemStack tool) {
        Material mat = block.getType();

        // 호박, 수박 예외 처리
        if (mat == Material.PUMPKIN || mat == Material.MELON) {
            Location loc = block.getLocation();
            activeBreaks.put(loc, player);
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> activeBreaks.remove(loc), 2L);
            block.breakNaturally(tool);
            return;
        }

        String blockKey = mat.getKey().toString();
        String blockDataStr = block.getBlockData().getAsString();
        Location loc = block.getLocation();

        activeBreaks.put(loc, player);
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> activeBreaks.remove(loc), 2L);

        // =========================================================
        // 🌟 [작물 로직] 행운/상위행운 보너스 공통 계산
        // =========================================================
        int vanillaFortune = tool.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FORTUNE);
        int advFortuneLevel = manager.getEnchantLevel(tool, "상위행운");

        int bonusAmount = 0;

        // 행운이나 상위행운이 하나라도 적용되어 있을 때
        if (vanillaFortune > 0 || advFortuneLevel > 0) {
            // 기본 10% + (일반행운 레벨 * 2%) + (상위행운 레벨 * 3%)
            int chance = 10 + (vanillaFortune * 2) + (advFortuneLevel * 3);

            if (chance > random.nextInt(100)) {
                bonusAmount = 1; // 확률에 당첨되면 보너스 1개 추가
            }
        }
        // =========================================================

        if (blockKey.contains("vinery")) {
            String fruitId = resolveCropItemId(blockKey);

            int amount = 1 + bonusAmount;

            if (fruitId.contains(":")) {
                org.bukkit.Bukkit.getServer().dispatchCommand(
                        org.bukkit.Bukkit.getConsoleSender(),
                        "minecraft:give " + player.getName() + " " + fruitId + " " + amount
                );
            } else {
                Material fruitMat = Material.matchMaterial(fruitId);
                if (fruitMat != null) block.getWorld().dropItemNaturally(loc, new ItemStack(fruitMat, amount));
            }
        } else {
            // 🌾 바닐라(일반) 작물 처리
            List<ItemStack> drops = new ArrayList<>(block.getDrops(tool, player));

            // 바닐라 작물의 경우, 드롭되는 첫 번째 아이템(주로 밀, 당근, 감자 등 본체)에 보너스 수량을 더해줍니다.
            if (!drops.isEmpty() && bonusAmount > 0) {
                ItemStack mainDrop = drops.get(0);
                mainDrop.setAmount(mainDrop.getAmount() + bonusAmount);
            }

            for (ItemStack drop : drops) {
                block.getWorld().dropItemNaturally(loc, drop);
            }
        }

        // 작물 1단계로 다시 심기
        if (block.getBlockData() instanceof Ageable ageable) {
            ageable.setAge(1);
            block.setBlockData(ageable);
        } else if (blockDataStr.contains("age=")) {
            try {
                block.setBlockData(org.bukkit.Bukkit.createBlockData(blockDataStr.replaceFirst("age=\\d+", "age=" + 1)));
            } catch (Exception e) {
                block.breakNaturally(tool); // 재조립 실패 시 기존처럼 파괴
            }
        } else {
            block.breakNaturally(tool);
        }

        block.getWorld().playSound(loc, Sound.BLOCK_CROP_BREAK, 1.0f, 1.0f);
    }

    @EventHandler
    public void onPlayerShearEntity(org.bukkit.event.player.PlayerShearEntityEvent event) {
        if (!(event.getEntity() instanceof org.bukkit.entity.Sheep sheep)) return;
        if (!sheep.isAdult()) return; // 새끼 양은 실제로 깎이지 않아 isSheared()가 갱신되지 않으므로, 반복 클릭 시 보너스가 무한 발동하는 것을 방지
        Player player = event.getPlayer();
        ItemStack shears = event.getItem();

        int sheepBlessingLvl = manager.getEnchantLevel(shears, "양의축복");
        if (!sheep.isSheared()) {
            if (sheepBlessingLvl > 0) {
                if (random.nextDouble() < (sheepBlessingLvl * 0.16)) {
                    String woolName = sheep.getColor().name() + "_WOOL";
                    Material woolMaterial = Material.matchMaterial(woolName);

                    if (woolMaterial != null) {
                        // 📦 개수 계산 로직
                        int extraAmount = 1; // 1~4레벨 기본 1개
                        if (sheepBlessingLvl >= 5) {
                            // 5레벨은 2개, 6레벨 이상은 2 + (레벨 - 5)개로 스케일링
                            extraAmount = 2 + (sheepBlessingLvl - 5);
                        }

                        sheep.getWorld().dropItemNaturally(sheep.getLocation(), new ItemStack(woolMaterial, extraAmount));
                        player.playSound(player.getLocation(), Sound.ENTITY_SHEEP_SHEAR, 1.0f, 1.2f);
                    }
                }
            }
        }
    }

    @EventHandler
    public void onPlayerTakeDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        ItemStack chestplate = player.getInventory().getChestplate();
        if (chestplate != null && chestplate.hasItemMeta()) {
            int regenLevel = manager.getEnchantLevel(chestplate, "재생의기운");
            if (regenLevel > 0) {
                int potionAmp = (regenLevel >= 3) ? 1 : 0;
                player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 100, potionAmp));
            }
        }
    }

    private Material getDynamicSmeltResult(Material raw) {
        if (smeltCache.containsKey(raw)) return smeltCache.get(raw);

        String name = raw.name();
        Material result = null;

        if (name.equals("RAW_IRON") || name.equals("IRON_ORE") || name.equals("DEEPSLATE_IRON_ORE")) result = Material.IRON_INGOT;
        else if (name.equals("RAW_GOLD") || name.equals("GOLD_ORE") || name.equals("DEEPSLATE_GOLD_ORE")) result = Material.GOLD_INGOT;
        else if (name.equals("RAW_COPPER") || name.equals("COPPER_ORE") || name.equals("DEEPSLATE_COPPER_ORE")) result = Material.COPPER_INGOT;
        else if (name.equals("ANCIENT_DEBRIS")) result = Material.NETHERITE_SCRAP;
        else if (name.equals("COBBLESTONE") || name.equals("COBBLED_DEEPSLATE")) result = Material.STONE;
        else if (name.equals("SAND") || name.equals("RED_SAND")) result = Material.GLASS;

        if (result != null) {
            smeltCache.put(raw, result);
            return result;
        }

        Iterator<org.bukkit.inventory.Recipe> iter = org.bukkit.Bukkit.recipeIterator();
        while (iter.hasNext()) {
            org.bukkit.inventory.Recipe recipe = iter.next();
            if (recipe instanceof org.bukkit.inventory.CookingRecipe cookingRecipe) {
                if (cookingRecipe.getInputChoice().test(new ItemStack(raw))) {
                    result = cookingRecipe.getResult().getType();
                    smeltCache.put(raw, result);
                    return result;
                }
            }
        }

        smeltCache.put(raw, null);
        return null;
    }

    private List<Block> getConnectedBlocks(Block startBlock, int maxLimit, boolean findLogs) {
        List<Block> result = new ArrayList<>();
        Queue<Block> queue = new LinkedList<>();
        Set<Block> visited = new HashSet<>();
        queue.add(startBlock);
        visited.add(startBlock);

        while (!queue.isEmpty() && result.size() < maxLimit) {
            Block b = queue.poll();
            result.add(b);
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        Block adj = b.getRelative(x, y, z);
                        if (!visited.contains(adj) && (findLogs ? isLog(adj) : isLeaf(adj))) {
                            visited.add(adj);
                            queue.add(adj);
                        }
                    }
                }
            }
        }
        return result;
    }

    private List<Block> getConnectedLeaves(List<Block> logs, int maxLimit) {
        List<Block> leaves = new ArrayList<>();
        Queue<Block> queue = new LinkedList<>(logs);
        Set<Block> visited = new HashSet<>(logs);

        while (!queue.isEmpty() && leaves.size() < maxLimit) {
            Block current = queue.poll();
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        Block adj = current.getRelative(x, y, z);
                        if (!visited.contains(adj) && isLeaf(adj)) {
                            visited.add(adj);
                            leaves.add(adj);
                            queue.add(adj);
                            if (leaves.size() >= maxLimit) return leaves;
                        }
                    }
                }
            }
        }
        return leaves;
    }

    private List<Block> getCropsInRadius(Block center, int level) {
        List<Block> crops = new ArrayList<>();

        int xRadius = 0;
        int zRadius = 0;
        for (int lvl = 1; lvl <= level; lvl++) {
            if (lvl % 2 == 1) {
                xRadius++;
            } else {
                zRadius++;
            }
        }
        for (int x = -xRadius; x <= xRadius; x++) {
            for (int z = -zRadius; z <= zRadius; z++) {
                Block b = center.getRelative(x, 0, z);
                if (isCrop(b)) crops.add(b);
            }
        }
        return crops;
    }

    private List<Block> get3x3Blocks(Player player, Block center) {
        List<Block> blocks = new ArrayList<>();
        org.bukkit.util.RayTraceResult rayTrace = player.rayTraceBlocks(5.0, org.bukkit.FluidCollisionMode.NEVER);
        if (rayTrace == null || rayTrace.getHitBlockFace() == null) return blocks;

        org.bukkit.block.BlockFace face = rayTrace.getHitBlockFace();
        int modX = face.getModX(), modY = face.getModY(), modZ = face.getModZ();

        for (int x = -1; x <= 1; x++) {
            for (int y = -1; y <= 1; y++) {
                for (int z = -1; z <= 1; z++) {
                    if (modX != 0 && x != 0) continue;
                    if (modY != 0 && y != 0) continue;
                    if (modZ != 0 && z != 0) continue;
                    blocks.add(center.getRelative(x, y, z));
                }
            }
        }
        return blocks;
    }

    private boolean isHammerTarget(Material type) {
        String name = type.name();
        return name.equals("STONE") || name.equals("DEEPSLATE")
                || name.equals("COBBLESTONE") || name.equals("COBBLED_DEEPSLATE")
                || name.equals("GRANITE") || name.equals("DIORITE") || name.equals("ANDESITE")
                || name.equals("TUFF") || name.equals("CALCITE") || name.equals("DRIPSTONE_BLOCK")
                || name.equals("BLACKSTONE") || name.equals("BASALT")
                || name.equals("NETHERRACK") || name.equals("END_STONE");
    }

    private boolean isLog(Block b) {
        String name = b.getType().name();
        return name.contains("LOG") || name.contains("STEM");
    }

    private boolean isLeaf(Block b) {
        String name = b.getType().name();
        return name.contains("LEAVES") || name.contains("WART_BLOCK");
    }

    private boolean isCrop(Block b) {
        Material m = b.getType();
        if (m == Material.SUGAR_CANE || m == Material.CACTUS || m == Material.BAMBOO || m == Material.KELP || m == Material.KELP_PLANT) return false;
        if (m == Material.PUMPKIN || m == Material.MELON) return true;
        if (b.getBlockData() instanceof Ageable) return true;
        return b.getBlockData().getAsString().contains("age=");
    }

    private boolean isFullyGrownCrop(Block b) {
        Material m = b.getType();
        if (m == Material.PUMPKIN || m == Material.MELON) return true;

        if (b.getBlockData() instanceof Ageable ageable) {
            return ageable.getAge() == ageable.getMaximumAge();
        }

        String blockDataStr = b.getBlockData().getAsString();
        String blockKey = m.getKey().toString();

        if (blockDataStr.contains("age=")) {
            try {
                int currentAge = Integer.parseInt(blockDataStr.split("age=")[1].split("[,|\\]]")[0]);
                int maxAge = getMaxAgeForBlock(blockKey, currentAge);
                return currentAge >= maxAge;
            } catch (Exception e) {
                return true;
            }
        }
        return false;
    }

    private int getMaxAgeForBlock(String blockKey, int currentAgeFallback) {
        if (blockKey.contains("tomato") || blockKey.contains("rice")) return 3;
        if (blockKey.contains("onion")) return 7;
        if (blockKey.contains("grape_bush")
                || blockKey.equals("vinery:apple_leaves")
                || blockKey.equals("vinery:dark_cherry_leaves")) return 3;
        if (blockKey.equals("vinery:grapevine_stem")) return 4;
        return 7;
    }

    // ==========================================
    // 🔥 상위행운 적용 대상 필터링 (JobAndBagPlugin의 config.yml 연동)
    // ==========================================
    private boolean isValidFortuneTarget(Material type) {
        String name = type.name();
        // 1. 블록 자체 드롭 방어 (바닐라 작물 예외 처리)
        if (type.isBlock()) {
            if (name.equals("MELON") || name.equals("PUMPKIN") || name.equals("SUGAR_CANE") ||
                    name.equals("BAMBOO") || name.equals("CACTUS") || name.equals("KELP") ||
                    name.contains("MUSHROOM") || name.equals("COCOA") ||
                    name.equals("SWEET_BERRY_BUSH") || name.equals("NETHER_WART")) {
                return true;
            }
            // 그 외의 일반 건축 블록, 모드 기계 블록은 행운 대상에서 원천 제외
            return false;
        }

        // 2. JobAndBagPlugin 의존성을 통한 동적 확인
        try {
            org.bukkit.plugin.Plugin jobPlugin = org.bukkit.Bukkit.getPluginManager().getPlugin("JobAndBagPlugin");
            if (jobPlugin != null && jobPlugin.isEnabled()) {
                org.bukkit.configuration.file.FileConfiguration config = jobPlugin.getConfig();
                String itemKey = type.getKey().toString().toLowerCase(); // ex: minecraft:coal_ore, farmersdelight:tomato 등

                // 광부 (MINER) 설정에 이 아이템이 있는지 확인
                if (config.contains("jobs.MINER." + itemKey)) return true;

                // 농부 (FARMER) 설정에 이 아이템이 있는지 확인
                if (config.contains("jobs.FARMER." + itemKey)) return true;

                // 건축가 (ARCHITECT) 설정에 이 아이템이 있는지 확인
                if (config.contains("jobs.ARCHITECT." + itemKey)) return true;

                // config의 키가 원본 블록이고 드롭템 키와 다를 수 있으므로 추가 매칭
                String cropItemId = resolveCropItemId(itemKey);
                if (config.contains("jobs.FARMER." + cropItemId)) return true;

                // 역으로 현재 확인하려는 아이템이 누군가의 cropItemId인지 확인 (보조 매칭)
                if (name.contains("RAW_") || name.contains("INGOT") || name.contains("GEM") ||
                        name.contains("SEED") || name.contains("BERRY") || name.contains("FRUIT") ||
                        name.contains("GRAPE") || name.contains("TOMATO") || name.contains("ONION")) {
                    return true;
                }

                return false;
            }
        } catch (Throwable t) {
            // 직업 플러그인이 로드되지 않았을 경우 무시하고 아래 기본 로직으로 폴백(Fallback)
        }

        // 3. 플러그인이 없거나 오류 발생 시 최소한의 이름 기반 안전장치
        if (name.contains("RAW_") || name.contains("INGOT") || name.contains("DUST") ||
                name.contains("GEM") || name.contains("SEED") || name.contains("CROP")) {
            return true;
        }

        return false;
    }
}