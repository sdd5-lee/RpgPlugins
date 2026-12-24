package org.farmPlugin.jobs.listener;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.farmPlugin.jobs.JobAndBagPlugin;
import org.farmPlugin.jobs.api.IFarmerPassiveProvider;
import org.farmPlugin.jobs.config.GimmickManager;
import org.farmPlugin.jobs.config.JobGimmick;
import org.farmPlugin.jobs.jobList.JobType;
import org.farmPlugin.jobs.jobdata.PlayerJobData;
import org.farmPlugin.jobs.jobdata.JobDataManager;

import java.util.Random;

public class JobPassiveListener implements Listener, IFarmerPassiveProvider {

    private final JobDataManager dataManager;
    private final GimmickManager gimmickManager;
    private final Random random = new Random();

    public JobPassiveListener(JobDataManager dataManager, GimmickManager gimmickManager) {
        this.dataManager = dataManager;
        this.gimmickManager = gimmickManager;

        // 🔗 [소프트 의존성] 다른 플러그인(UtilityCore 등)이 하드 의존성 없이
        // 농부 패시브 로직을 호출할 수 있도록 서비스로 등록.
        // JobAndBagPlugin이 없거나 이 리스너가 로드되지 않으면 등록 자체가
        // 안 되므로, 호출 측은 getRegistration()이 null인지만 확인하면 된다.
        Bukkit.getServicesManager().register(
                IFarmerPassiveProvider.class,
                this,
                org.bukkit.plugin.java.JavaPlugin.getPlugin(JobAndBagPlugin.class),
                org.bukkit.plugin.ServicePriority.Normal
        );
    }

    // ==========================================
    // 🔗 [외부 연동] IFarmerPassiveProvider 구현
    // ==========================================
    @Override
    public boolean applyFarmerPassive(Player player, Block block, String blockKey) {
        PlayerJobData jobData = dataManager.getJobData(player.getUniqueId());
        if (jobData == null || jobData.getCurrentJob() != JobType.FARMER) return false;

        JobGimmick gimmick = gimmickManager.getGimmick(JobType.FARMER, blockKey);
        if (gimmick == null) gimmick = gimmickManager.getGimmick(JobType.FARMER, getCropItemId(blockKey));
        if (gimmick == null) return false;

        applyFarmerPassiveLogic(player, block, blockKey, jobData);
        return true;
    }

    // ==========================================
    // 🎣 1. [접속] 낚시꾼 영구 스탯 업데이트
    // ==========================================
    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        updateFishermanLuck(event.getPlayer());
    }

    public void updateFishermanLuck(Player player) {
        Attribute luck = Registry.ATTRIBUTE.get(NamespacedKey.minecraft("luck"));
        if (luck == null) luck = Registry.ATTRIBUTE.get(NamespacedKey.minecraft("generic.luck"));
        if (luck == null) return;

        AttributeInstance luckAttr = player.getAttribute(luck);
        if (luckAttr == null) return;

        NamespacedKey key = new NamespacedKey(org.bukkit.plugin.java.JavaPlugin.getPlugin(JobAndBagPlugin.class), "fisherman_luck");

        for (org.bukkit.attribute.AttributeModifier mod : luckAttr.getModifiers()) {
            if (mod.getKey().equals(key)) luckAttr.removeModifier(mod);
        }

        PlayerJobData jobData = dataManager.getJobData(player.getUniqueId());
        if (jobData == null || jobData.getCurrentJob() != JobType.FISHERMAN) return;

        double tierBonusChance = jobData.getCurrentTier().getBonusChance();
        double luckAmount = tierBonusChance * 10.0;

        if (luckAmount > 0) {
            org.bukkit.attribute.AttributeModifier modifier = new org.bukkit.attribute.AttributeModifier(
                    key, luckAmount, org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER, org.bukkit.inventory.EquipmentSlotGroup.ANY
            );
            luckAttr.addModifier(modifier);
        }
    }
    // ==========================================
    // 🌾 2. [농부] 우클릭 자동 수확 로직 (All Users)
    // ==========================================
    @EventHandler
    public void onCropRightClick(PlayerInteractEvent event) {
        if (event.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) return;
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) return;

        Block block = event.getClickedBlock();
        if (block == null) return;

        Player player = event.getPlayer();
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE) return;

        String blockDataStr = block.getBlockData().getAsString();
        String blockKey = block.getType().getKey().toString();

        boolean isPumpkinOrMelon = blockKey.equals("minecraft:pumpkin") || blockKey.equals("minecraft:melon");
        boolean isFullyGrown = false;
        boolean isVanillaAgeable = block.getBlockData() instanceof Ageable;

        if (isPumpkinOrMelon) {
            isFullyGrown = true;
        } else if (isVanillaAgeable) {
            Ageable ageable = (Ageable) block.getBlockData();
            if (ageable.getAge() == ageable.getMaximumAge()) isFullyGrown = true;
        } else if (blockDataStr.contains("age=")) {
            try {
                int currentAge = Integer.parseInt(blockDataStr.split("age=")[1].split("[,|\\]]")[0]);
                int maxAge = getMaxAgeForBlock(blockKey);
                if (currentAge >= maxAge) isFullyGrown = true;
            } catch (Exception ignored) {
                isFullyGrown = true;
            }
        }

        if (isFullyGrown) {
            if (blockKey.contains("vinery")) {
                PlayerJobData jobData = dataManager.getJobData(player.getUniqueId());
                if (jobData != null && jobData.getCurrentJob() == JobType.FARMER) {
                    applyFarmerPassiveLogic(player, block, blockKey, jobData);
                }
                return;
            }

            // ==========================================
            // 🌾 [바닐라 및 파머스] 플러그인 자체 우클릭 수확 기능 (원상 복구)
            // ==========================================
            java.util.Collection<ItemStack> drops = block.getDrops(player.getInventory().getItemInMainHand(), player);
            boolean seedRemoved = false;
            Material seedMaterial = getSeedMaterial(block.getType());

            for (ItemStack drop : drops) {
                if (!isPumpkinOrMelon && drop.getType() == seedMaterial) {
                    if (drop.getType().name().contains("SEED")) {
                        drop.setAmount(0); // 🚫 원래 짜두신 대로 씨앗 드롭 완벽 차단
                    } else {
                        if (!seedRemoved) {
                            drop.setAmount(drop.getAmount() - 1); // 당근, 감자는 1개만 차감
                            seedRemoved = true;
                        }
                    }
                }
                if (drop.getAmount() > 0) {
                    block.getWorld().dropItemNaturally(block.getLocation(), drop);
                }
            }

            if (isPumpkinOrMelon) {
                block.setType(Material.AIR);
            } else if (isVanillaAgeable) {
                Ageable ageable = (Ageable) block.getBlockData();
                if (blockKey.contains("tomato")) ageable.setAge(1);
                else ageable.setAge(0);
                block.setBlockData(ageable);
            } else {
                try {
                    if (blockKey.contains("tomato")) {
                        block.setBlockData(org.bukkit.Bukkit.createBlockData(blockDataStr.replaceFirst("age=\\d+", "age=1")));
                    } else {
                        block.setBlockData(org.bukkit.Bukkit.createBlockData(blockDataStr.replaceFirst("age=\\d+", "age=0")));
                    }
                } catch (Exception e) {
                    block.breakNaturally();
                }
            }

            block.getWorld().playSound(block.getLocation(), org.bukkit.Sound.BLOCK_CROP_BREAK, 1.0f, 1.0f);

            PlayerJobData jobData = dataManager.getJobData(player.getUniqueId());
            if (jobData != null && jobData.getCurrentJob() == JobType.FARMER) {
                applyFarmerPassiveLogic(player, block, blockKey, jobData);
            }
            event.setCancelled(true);
        }
    }
    // ==========================================
    // 🧱 3. [이벤트 라우터] 블록 파괴 시 직업별 분기
    // ==========================================
    @EventHandler
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE) return;

        PlayerJobData jobData = dataManager.getJobData(player.getUniqueId());
        if (jobData == null || jobData.getCurrentJob() == null) return;

        Block block = event.getBlock();
        JobType type = jobData.getCurrentJob();

        if (block.hasMetadata("placed_by_player")) {
            org.bukkit.plugin.Plugin plugin = org.bukkit.plugin.java.JavaPlugin.getPlugin(JobAndBagPlugin.class);
            block.removeMetadata("placed_by_player", plugin);

            Material mat = block.getType();
            boolean isMultiStage = mat == Material.SUGAR_CANE;

            if (type != JobType.FARMER || isMultiStage) {
                return;
            }
        }

        switch (type) {
//            case FARMER -> handleFarmerBreak(event, player, block, jobData);
            case MINER -> handleMinerBreak(player, block, jobData);
            case ARCHITECT -> handleArchitectBreak(player, block, jobData);
            default -> {}
        }
    }
    /*    // ==========================================
    // 🌾 3-1. 농부 파괴 로직 (좌클릭)
    // ==========================================
        private void handleFarmerBreak(BlockBreakEvent event, Player player, Block block, PlayerJobData jobData) {
            String blockKey = block.getType().getKey().toString();
            Material mat = block.getType();

            if (mat == Material.SUGAR_CANE) {
                applyFarmerPassiveLogic(player, block, blockKey, jobData);
                Block above = block.getRelative(org.bukkit.block.BlockFace.UP);
                while (above.getType() == mat) {
                    if (!above.hasMetadata("placed_by_player")) {
                        applyFarmerPassiveLogic(player, above, blockKey, jobData);
                    }
                    above = above.getRelative(org.bukkit.block.BlockFace.UP);
                }
                return;
            }

            String blockDataStr = block.getBlockData().getAsString();
            boolean isFullyGrown = false;

            if (blockKey.equals("minecraft:pumpkin") || blockKey.equals("minecraft:melon")) {
                isFullyGrown = true;
            } else if (block.getBlockData() instanceof Ageable) {
                Ageable ageable = (Ageable) block.getBlockData();
                if (ageable.getAge() == ageable.getMaximumAge()) isFullyGrown = true;
            } else {
                if (blockDataStr.contains("age=")) {
                    try {
                        int currentAge = Integer.parseInt(blockDataStr.split("age=")[1].split("[,|\\]]")[0]);
                        int maxAge = getMaxAgeForBlock(blockKey);
                        if (currentAge >= maxAge) isFullyGrown = true;
                    } catch (Exception e) {
                        isFullyGrown = true;
                    }
                } else {
                    isFullyGrown = true;
                }
            }

            if (!isFullyGrown) return;

            // 💡 1. 직업 패시브(보너스 템) 지급
            applyFarmerPassiveLogic(player, block, blockKey, jobData);

            // 💡 2. 다시 심어주기 구현 (Vinery 등 모두 적용)
            // 유저가 블록을 깨는 바닐라 동작(드롭 등)이 끝난 직후 1틱 뒤에 해당 자리에 다시 심음
            if (!blockKey.equals("minecraft:pumpkin") && !blockKey.equals("minecraft:melon")) {
                org.bukkit.Bukkit.getScheduler().runTask(org.bukkit.plugin.java.JavaPlugin.getPlugin(JobAndBagPlugin.class), () -> {
                    try {
                        if (blockKey.contains("tomato") || blockKey.contains("vinery")) {
                            block.setBlockData(org.bukkit.Bukkit.createBlockData(blockDataStr.replaceFirst("age=\\d+", "age=1")));
                        } else {
                            block.setBlockData(org.bukkit.Bukkit.createBlockData(blockDataStr.replaceFirst("age=\\d+", "age=0")));
                        }
                    } catch (Exception e) {}
                });
            }
        }*/
    // ==========================================
    // 🎁 농부 패시브(추가 보너스 아이템) 로직
    // ==========================================
    private void applyFarmerPassiveLogic(Player player, Block block, String blockKey, PlayerJobData jobData) {
        JobGimmick gimmick = gimmickManager.getGimmick(JobType.FARMER, blockKey);

        if (gimmick == null) {
            gimmick = gimmickManager.getGimmick(JobType.FARMER, getCropItemId(blockKey));
        }

        if (gimmick == null) return;

        double tierBonusChance = jobData.getCurrentTier().getBonusChance();

        // Extra Drop
        if (gimmick.getExtraDrop() != null && !gimmick.getExtraDrop().isEmpty()) {
            double finalDropChance = gimmick.getExtraChance() * (1.0 + tierBonusChance);
            if (random.nextDouble() < finalDropChance) {
                String dropItem = gimmick.getExtraDrop();
                if (dropItem.startsWith("pool_")) {
                    String tierName = rollJobItemTier(jobData);
                    dropItem = "kubejs:" + dropItem.replace("pool_", "") + "_" + tierName;
                }

                if (dropItem.contains(":")) {
                    org.bukkit.Bukkit.getServer().dispatchCommand(org.bukkit.Bukkit.getConsoleSender(), "minecraft:give " + player.getName() + " " + dropItem + " 1");
                } else {
                    Material extraMaterial = Material.matchMaterial(dropItem);
                    if (extraMaterial != null) player.getWorld().dropItemNaturally(player.getLocation(), new ItemStack(extraMaterial, 1));
                }
            }
        }

        // Lucky Box
        if (gimmick.getLuckyBoxChance() > 0) {
            double finalBoxChance = gimmick.getLuckyBoxChance() * (1.0 + (tierBonusChance / 2.0));
            if (random.nextDouble() < finalBoxChance) dropLuckyBox(player, JobType.FARMER);
        }

        // Quality Food (별 붙은 아이템)
        if (gimmick.getQualityChance() > 0) {
            double finalQualityChance = gimmick.getQualityChance() * (1.0 + tierBonusChance);
            if (random.nextDouble() < finalQualityChance) {
                String itemId = getCropItemId(blockKey);
                double diamondChance = 0.05 + (tierBonusChance * 0.05);
                double goldChance = 0.15 + (tierBonusChance * 0.15);

                double roll = random.nextDouble();
                int qualityLevel = 1;
                String qualityType = "quality_food:iron";

                if (roll < diamondChance) {
                    qualityLevel = 3;
                    qualityType = "quality_food:diamond";
                } else if (roll < (diamondChance + goldChance)) {
                    qualityLevel = 2;
                    qualityType = "quality_food:gold";
                }

                String componentTag = "[quality_food:quality={level:" + qualityLevel + ",type:\"" + qualityType + "\"}]";
                org.bukkit.Bukkit.getServer().dispatchCommand(org.bukkit.Bukkit.getConsoleSender(), "minecraft:give " + player.getName() + " " + itemId + componentTag + " 1");
            }
        }
    }

    // ==========================================
    // ⛏️ 3-2. 광부 파괴 로직
    // ==========================================
    private void handleMinerBreak(Player player, Block block, PlayerJobData jobData) {
        String blockKey = block.getType().getKey().toString();
        applyMinerPassiveLogic(player, blockKey, jobData);

        Material mat = block.getType();
        if (mat == Material.DIAMOND_ORE || mat == Material.DEEPSLATE_DIAMOND_ORE) {
            String tierName = jobData.getCurrentTier().name().toUpperCase();
            double dropChance = 0.15;
            if (tierName.contains("RARE")) dropChance = 0.25;
            else if (tierName.contains("EPIC")) dropChance = 0.35;
            else if (tierName.contains("LEGEND")) dropChance = 0.50;

            if (random.nextDouble() < dropChance) {
                String boxCommand = "minecraft:give " + player.getName() + " minecraft:chest[custom_name='{\"extra\":[{\"bold\":true,\"color\":\"gold\",\"italic\":false,\"obfuscated\":false,\"strikethrough\":false,\"text\":\"[랜덤상자] \",\"underlined\":false},{\"bold\":false,\"color\":\"white\",\"italic\":false,\"obfuscated\":false,\"strikethrough\":false,\"text\":\"수정상자\",\"underlined\":false}],\"text\":\"\"}',lore=['{\"extra\":[{\"bold\":false,\"color\":\"dark_gray\",\"italic\":false,\"obfuscated\":false,\"strikethrough\":true,\"text\":\"------------------------\",\"underlined\":false}],\"text\":\"\"}','{\"extra\":[{\"bold\":false,\"color\":\"gray\",\"italic\":false,\"obfuscated\":false,\"strikethrough\":false,\"text\":\"바닥에 대고 \",\"underlined\":false},{\"bold\":false,\"color\":\"yellow\",\"italic\":false,\"obfuscated\":false,\"strikethrough\":false,\"text\":\"우클릭\",\"underlined\":false},{\"bold\":false,\"color\":\"gray\",\"italic\":false,\"obfuscated\":false,\"strikethrough\":false,\"text\":\"하시면 상자가 열리며\",\"underlined\":false}],\"text\":\"\"}','{\"extra\":[{\"bold\":false,\"color\":\"gray\",\"italic\":false,\"obfuscated\":false,\"strikethrough\":false,\"text\":\"내용물 중 \",\"underlined\":false},{\"bold\":false,\"color\":\"aqua\",\"italic\":false,\"obfuscated\":false,\"strikethrough\":false,\"text\":\"랜덤으로 1개의 아이템\",\"underlined\":false},{\"bold\":false,\"color\":\"gray\",\"italic\":false,\"obfuscated\":false,\"strikethrough\":false,\"text\":\"을 획득합니다.\",\"underlined\":false}],\"text\":\"\"}','{\"extra\":[{\"bold\":false,\"color\":\"dark_gray\",\"italic\":false,\"obfuscated\":false,\"strikethrough\":true,\"text\":\"------------------------\",\"underlined\":false}],\"text\":\"\"}'],custom_data={PublicBukkitValues:{\"utilitycore:random_box_id\":\"수정상자\"}}] 1";
                org.bukkit.Bukkit.getServer().dispatchCommand(org.bukkit.Bukkit.getConsoleSender(), boxCommand);
                player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 2.0f);
                player.sendMessage("§b[광부] §f다이아몬드를 채굴하여 §e수정상자§f를 획득했습니다!");
            }
        }
    }

    private void applyMinerPassiveLogic(Player player, String blockKey, PlayerJobData jobData) {
        JobGimmick gimmick = gimmickManager.getGimmick(JobType.MINER, blockKey);
        if (gimmick == null) return;

        double tierBonusChance = jobData.getCurrentTier().getBonusChance();

        ItemStack tool = player.getInventory().getItemInMainHand();
        int vanillaFortune = tool.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FORTUNE);
        int advFortune = 0;

        if (tool.hasItemMeta()) {
            NamespacedKey advKey = new NamespacedKey("utilitycore", "ench_adv_fortune");
            advFortune = tool.getItemMeta().getPersistentDataContainer().getOrDefault(advKey, org.bukkit.persistence.PersistentDataType.INTEGER, 0);
        }

        int totalFortuneLevel = vanillaFortune + advFortune;
        int fortuneBonus;
        if (totalFortuneLevel > 8) {
            fortuneBonus = 2;
        } else if (totalFortuneLevel > 0 && random.nextDouble() < 0.5) {
            fortuneBonus = 1;
        } else {
            fortuneBonus = 0;
        }
        int finalAmount = 1 + fortuneBonus;

        if (gimmick.getExtraDrop() != null && !gimmick.getExtraDrop().isEmpty()) {
            double finalDropChance = gimmick.getExtraChance() * (1.0 + tierBonusChance) * 1.25;
            if (random.nextDouble() < finalDropChance) {
                String dropItem = gimmick.getExtraDrop();
                if (dropItem.startsWith("pool_")) {
                    String tierName = rollJobItemTier(jobData);
                    dropItem = "kubejs:" + dropItem.replace("pool_", "") + "_" + tierName;
                }

                if (dropItem.contains(":")) {
                    org.bukkit.Bukkit.getServer().dispatchCommand(
                            org.bukkit.Bukkit.getConsoleSender(),
                            "minecraft:give " + player.getName() + " " + dropItem + " " + finalAmount
                    );
                } else {
                    Material extraMaterial = Material.matchMaterial(dropItem);
                    if (extraMaterial != null) {
                        java.util.HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(new ItemStack(extraMaterial, finalAmount));
                        for (ItemStack leftoverItem : leftover.values()) {
                            player.getWorld().dropItemNaturally(player.getLocation(), leftoverItem);
                        }
                    }
                }
            }
        }
        if (gimmick.getLuckyBoxChance() > 0) {
            double finalBoxChance = gimmick.getLuckyBoxChance() * (1.0 + (tierBonusChance / 2.0));
            if (random.nextDouble() < finalBoxChance) dropLuckyBox(player, JobType.MINER);
        }
    }

    // ==========================================
    // 🪓 3-3. 건축가 파괴(벌목) 로직
    // ==========================================
    private void handleArchitectBreak(Player player, Block block, PlayerJobData jobData) {
        String blockKey = block.getType().getKey().toString();
        if (!blockKey.endsWith("_log") && !blockKey.endsWith("_wood") && !blockKey.endsWith("_stem")) return;
        applyArchitectPassiveLogic(player, blockKey, jobData);
    }

    private void applyArchitectPassiveLogic(Player player, String blockKey, PlayerJobData jobData) {
        JobGimmick gimmick = gimmickManager.getGimmick(JobType.ARCHITECT, blockKey);
        if (gimmick == null) return;

        double tierBonusChance = jobData.getCurrentTier().getBonusChance();
        if (gimmick.getExtraDrop() != null && !gimmick.getExtraDrop().isEmpty()) {
            double finalDropChance = gimmick.getExtraChance() * (1.0 + tierBonusChance) * 1.5;
            if (random.nextDouble() < finalDropChance) {
                String dropItem = gimmick.getExtraDrop();
                if (dropItem.startsWith("pool_")) {
                    String tierName = rollJobItemTier(jobData);
                    dropItem = "kubejs:" + dropItem.replace("pool_", "") + "_" + tierName;
                }

                if (dropItem.contains(":")) {
                    org.bukkit.Bukkit.getServer().dispatchCommand(org.bukkit.Bukkit.getConsoleSender(), "minecraft:give " + player.getName() + " " + dropItem + " 1");
                } else {
                    Material extraMaterial = Material.matchMaterial(dropItem);
                    if (extraMaterial != null) player.getWorld().dropItemNaturally(player.getLocation(), new ItemStack(extraMaterial, 1));
                }
            }
        }

        if (gimmick.getLuckyBoxChance() > 0) {
            double finalBoxChance = gimmick.getLuckyBoxChance() * (1.0 + (tierBonusChance / 2.0));
            if (random.nextDouble() < finalBoxChance) dropLuckyBox(player, JobType.ARCHITECT);
        }
    }

    // ==========================================
    // ⚔️ 4. 모험가 사냥 이벤트
    // ==========================================
    @EventHandler
    public void onMobKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || killer.getGameMode() == org.bukkit.GameMode.CREATIVE) return;

        PlayerJobData jobData = dataManager.getJobData(killer.getUniqueId());
        if (jobData == null || jobData.getCurrentJob() != JobType.ADVENTURER) return;

        String entityKey = event.getEntity().getType().getKey().toString();
        JobGimmick gimmick = gimmickManager.getGimmick(JobType.ADVENTURER, entityKey);
        if (gimmick == null) return;

        double tierBonusChance = jobData.getCurrentTier().getBonusChance();
        if (gimmick.getExtraDrop() != null && !gimmick.getExtraDrop().isEmpty()) {
            double finalDropChance = gimmick.getExtraChance() * (1.0 + tierBonusChance) * 1.5;
            if (random.nextDouble() < finalDropChance) {
                String dropItem = gimmick.getExtraDrop();
                if (dropItem.startsWith("pool_")) {
                    String tierName = rollJobItemTier(jobData);
                    dropItem = "kubejs:" + dropItem.replace("pool_", "") + "_" + tierName;
                }

                if (dropItem.contains(":")) {
                    org.bukkit.Bukkit.getServer().dispatchCommand(org.bukkit.Bukkit.getConsoleSender(), "minecraft:give " + killer.getName() + " " + dropItem + " 1");
                } else {
                    Material extraMaterial = Material.matchMaterial(dropItem);
                    if (extraMaterial != null) event.getEntity().getWorld().dropItemNaturally(event.getEntity().getLocation(), new ItemStack(extraMaterial, 1));
                }
            }
        }
        if (gimmick.getLuckyBoxChance() > 0) {
            double finalBoxChance = gimmick.getLuckyBoxChance() * (1.0 + (tierBonusChance / 2.0));
            if (random.nextDouble() < finalBoxChance) dropLuckyBox(killer, JobType.ADVENTURER);
        }
    }

    // ==========================================
    // 🐟 5. 낚시 이벤트
    // ==========================================
    @EventHandler(priority = org.bukkit.event.EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() == org.bukkit.GameMode.CREATIVE) return;

        PlayerJobData jobData = dataManager.getJobData(player.getUniqueId());
        if (jobData == null || jobData.getCurrentJob() != JobType.FISHERMAN) return;

        double tierBonusChance = jobData.getCurrentTier().getBonusChance();
        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH) {
            if (!(event.getCaught() instanceof org.bukkit.entity.Item caught)) return;

            ItemStack fishItem = caught.getItemStack();
            ItemMeta meta = fishItem.getItemMeta();
            if (meta != null) {
                NamespacedKey key = new NamespacedKey(org.bukkit.plugin.java.JavaPlugin.getPlugin(JobAndBagPlugin.class), "job_price_multiplier");
                meta.getPersistentDataContainer().set(key, org.bukkit.persistence.PersistentDataType.DOUBLE, 1.0 + tierBonusChance);
                fishItem.setItemMeta(meta);
                caught.setItemStack(fishItem);
            }
            if (random.nextDouble() < (0.05 + (tierBonusChance / 2.0))) {
                dropLuckyBox(player, JobType.FISHERMAN);
            }
        }
    }

    // ==========================================
    // 🛠️ 6. 메타데이터 및 유틸리티
    // ==========================================
    @EventHandler
    public void onBlockPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        org.bukkit.plugin.Plugin plugin = org.bukkit.plugin.java.JavaPlugin.getPlugin(JobAndBagPlugin.class);
        block.setMetadata("placed_by_player", new org.bukkit.metadata.FixedMetadataValue(plugin, true));
    }

    // ==========================================
    // 🛠️ 6. 메타데이터 및 유틸리티
    // ==========================================
    @EventHandler
    public void onBlockDropItem(BlockDropItemEvent event) {
        event.getItems().removeIf(item -> {
            String itemName = item.getItemStack().getType().getKey().toString();
            return itemName.contains("vinery") && (itemName.contains("seed") || itemName.contains("bush") || itemName.contains("stem"));
        });

        // (기존 바닐라 클린업 로직 유지)
        for (org.bukkit.entity.Item item : event.getItems()) {
            ItemStack stack = item.getItemStack();
            String typeName = stack.getType().name();
            if (typeName.contains("SEED") || typeName.contains("SAPLING")) {
                ItemStack cleanSeed = new ItemStack(stack.getType(), stack.getAmount());
                item.setItemStack(cleanSeed);
            }
        }
    }

    private void dropLuckyBox(Player player, JobType jobType) {
        String boxId = switch (jobType) {
            case MINER -> "kubejs:box_miner_basic";
            case ARCHITECT -> "kubejs:box_architect_basic";
            case ADVENTURER -> "kubejs:box_adventurer_basic";
            case FARMER -> "kubejs:box_farmer_basic";
            case FISHERMAN -> "kubejs:box_fisherman_basic";
            default -> "";
        };

        if (boxId.isEmpty()) return;
        org.bukkit.Bukkit.getServer().dispatchCommand(org.bukkit.Bukkit.getConsoleSender(), "minecraft:give " + player.getName() + " " + boxId + " 1");
        player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.0f);
    }

    private String rollJobItemTier(PlayerJobData jobData) {
        String currentTier = jobData.getCurrentTier().name().toUpperCase();
        double poolRoll = random.nextDouble();

        if (currentTier.contains("LEGEND")) {
            if (poolRoll < 0.40) return "legend";
            else if (poolRoll < 0.70) return "epic";
            else if (poolRoll < 0.90) return "rare";
            else return "normal";
        }
        else if (currentTier.contains("EPIC")) {
            if (poolRoll < 0.50) return "epic";
            else if (poolRoll < 0.80) return "rare";
            else return "normal";
        }
        else if (currentTier.contains("RARE")) {
            if (poolRoll < 0.70) return "rare";
            else return "normal";
        }
        else {
            return "normal";
        }
    }

    private int getMaxAgeForBlock(String blockKey) {
        if (blockKey.contains("tomato") || blockKey.contains("rice")) return 3;
        if (blockKey.contains("onion")) return 7;
        if (blockKey.contains("grape_bush") || blockKey.equals("vinery:apple_leaves") || blockKey.equals("vinery:dark_cherry_leaves")) return 3;
        return 7;
    }

    private Material getSeedMaterial(Material cropType) {
        return switch (cropType) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case PUMPKIN_STEM -> Material.PUMPKIN_SEEDS;
            case MELON_STEM -> Material.MELON_SEEDS;
            case COCOA -> Material.COCOA_BEANS;
            case NETHER_WART -> Material.NETHER_WART;
            case SWEET_BERRY_BUSH -> Material.SWEET_BERRIES;
            default -> cropType;
        };
    }

    @Override
    public String getCropItemId(String blockKey) {
        return switch (blockKey) {
            case "minecraft:wheat" -> "minecraft:wheat";
            case "minecraft:carrots" -> "minecraft:carrot";
            case "minecraft:potatoes" -> "minecraft:potato";
            case "minecraft:beetroots" -> "minecraft:beetroot";
            case "minecraft:cocoa" -> "minecraft:cocoa_beans";
            case "minecraft:sweet_berry_bush" -> "minecraft:sweet_berries";
            case "minecraft:nether_wart" -> "minecraft:nether_wart";
            case "minecraft:pumpkin_stem", "minecraft:attached_pumpkin_stem", "minecraft:pumpkin" -> "minecraft:pumpkin";
            case "minecraft:melon_stem", "minecraft:attached_melon_stem", "minecraft:melon" -> "minecraft:melon";
            case "farmersdelight:tomatoes", "farmersdelight:budding_tomatoes" -> "farmersdelight:tomato";
            case "farmersdelight:cabbages" -> "farmersdelight:cabbage";
            case "farmersdelight:onions" -> "farmersdelight:onion";
            case "farmersdelight:rice_crop", "farmersdelight:rice_panicles" -> "farmersdelight:rice_panicle";
            case "vinery:white_grape_bush", "vinery:grape_bush_white" -> "vinery:white_grape";
            case "vinery:red_grape_bush", "vinery:grape_bush_red" -> "vinery:red_grape";
            case "vinery:savanna_white_grape_bush", "vinery:savanna_grape_bush_white" -> "vinery:savanna_grapes_white";
            case "vinery:savanna_red_grape_bush", "vinery:savanna_grape_bush_red" -> "vinery:savanna_grapes_red";
            case "vinery:jungle_white_grape_bush", "vinery:jungle_grape_bush_white" -> "vinery:jungle_grapes_white";
            case "vinery:jungle_red_grape_bush", "vinery:jungle_grape_bush_red" -> "vinery:jungle_grapes_red";
            case "vinery:taiga_white_grape_bush", "vinery:taiga_grape_bush_white" -> "vinery:taiga_grapes_white";
            case "vinery:taiga_red_grape_bush", "vinery:taiga_grape_bush_red" -> "vinery:taiga_grapes_red";
            case "vinery:dark_cherry_leaves" -> "vinery:cherry";
            case "vinery:apple_leaves" -> "minecraft:apple";
            default -> blockKey;
        };
    }
}