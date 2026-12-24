package org.farmPlugin.jobs.listener;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.jobs.jobList.JobTier;
import org.farmPlugin.jobs.jobList.JobType;
import org.farmPlugin.jobs.jobdata.JobDataManager;
import org.farmPlugin.jobs.jobdata.PlayerJobData;

import java.util.Optional;

public class JobItemListener implements Listener {

    private final JobDataManager dataManager;
    private final NamespacedKey jobTicketKey;
    private final NamespacedKey promotionTicketKey;
    private final NamespacedKey bagExpansionKey;

    public JobItemListener(JavaPlugin plugin, JobDataManager dataManager) {
        this.dataManager = dataManager;
        this.jobTicketKey = new NamespacedKey(plugin, "job_ticket");
        this.promotionTicketKey = new NamespacedKey(plugin, "promotion_ticket");
        this.bagExpansionKey = new NamespacedKey(plugin, "bag_expansion_ticket");
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        ItemStack item = event.getItem();

        if (item == null || !item.hasItemMeta()) return;
        ItemMeta meta = item.getItemMeta();

        // 1. [전직서] 우클릭 처리
        if (meta.getPersistentDataContainer().has(jobTicketKey, PersistentDataType.STRING)) {
            event.setCancelled(true);

            String targetJobName = meta.getPersistentDataContainer().get(jobTicketKey, PersistentDataType.STRING);
            JobType targetJob;
            try {
                targetJob = JobType.valueOf(targetJobName);
            } catch (IllegalArgumentException e) {
                return;
            }

            dataManager.createOrUpdateJob(player.getUniqueId(), targetJob);
            player.sendMessage("§a성공적으로 §e" + targetJob.getName() + "§a 직업으로 전직하였습니다!");
            item.setAmount(item.getAmount() - 1);

            // ★ 전직 즉시 낚시꾼 행운 스탯 새로고침
            new org.farmPlugin.jobs.listener.JobPassiveListener(dataManager, null).updateFishermanLuck(player);

            return;
        }

        // 2. [승급서] 우클릭 처리
        if (meta.getPersistentDataContainer().has(promotionTicketKey, PersistentDataType.STRING)) {
            event.setCancelled(true);

            PlayerJobData jobData = dataManager.getJobData(player.getUniqueId());
            if (jobData == null || jobData.getCurrentJob() == null) {
                player.sendMessage("§c전직을 먼저 해야 승급을 할 수 있습니다.");
                return;
            }

            Optional<JobTier> nextTier = jobData.getCurrentTier().next();
            if (nextTier.isPresent()) {
                jobData.setCurrentTier(nextTier.get());
                player.sendMessage("§a축하합니다! §e" + nextTier.get().name() + "§a 티어로 승급했습니다!");

                String tierName = nextTier.get().name().toLowerCase();
                String jobName = jobData.getCurrentJob().name().toLowerCase();
                String boxId = "kubejs:box_" + jobName + "_" + tierName;
                org.bukkit.Bukkit.dispatchCommand(org.bukkit.Bukkit.getConsoleSender(), "minecraft:give " + player.getName() + " " + boxId + " 1");

                item.setAmount(item.getAmount() - 1);

                // ★ 승급 즉시 낚시꾼 보너스 행운 스탯 추가 적용
                new org.farmPlugin.jobs.listener.JobPassiveListener(dataManager, null).updateFishermanLuck(player);
            } else {
                player.sendMessage("§c이미 최고 티어인 레전드 단계입니다.");
            }
        }

        // 3. [가방 확장권] 우클릭 처리
        if (meta.getPersistentDataContainer().has(bagExpansionKey, PersistentDataType.STRING)) {
            event.setCancelled(true);

            org.farmPlugin.jobs.bag.serverBag bag = org.farmPlugin.jobs.bag.serverBag.getBag(player);

            if (bag.getSize() >= 36) {
                player.sendMessage("§c가방이 이미 최대 크기(4줄)입니다.");
                return;
            }

            bag.expandBag();

            int currentRow = bag.getSize() / 9;
            player.sendMessage("§a가방이 성공적으로 1줄 확장되었습니다! (현재: " + currentRow + "줄)");

            item.setAmount(item.getAmount() - 1);
            return;
        }
    }
}