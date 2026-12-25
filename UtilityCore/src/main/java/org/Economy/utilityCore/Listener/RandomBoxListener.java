package org.Economy.utilityCore.Listener;

import org.Economy.utilityCore.ItemGiver;
import org.Economy.utilityCore.manager.RandomBoxBlockManager;
import org.Economy.utilityCore.manager.RandomBoxManager;
import org.Economy.utilityCore.manager.RandomBoxSpinManager;
import org.farmPlugin.bankSystem.BankSystem;
import org.farmPlugin.bankSystem.BankManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.Arrays;
import java.util.List;

public class RandomBoxListener implements Listener {

    private static final String ORIGIN = "랜덤상자";

    private final RandomBoxManager boxManager;
    private final RandomBoxBlockManager blockManager;
    private final RandomBoxSpinManager spinManager;
    private final boolean bankAvailable;

    public RandomBoxListener(RandomBoxManager boxManager, RandomBoxBlockManager blockManager, RandomBoxSpinManager spinManager) {
        this.boxManager = boxManager;
        this.blockManager = blockManager;
        this.spinManager = spinManager;
        this.bankAvailable = checkBankAvailable();
    }

    private boolean checkBankAvailable() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("BankSystem");
        boolean available = plugin != null && plugin.isEnabled();
        if (!available) {
            Bukkit.getLogger().warning("[UtilityCore] BankSystem을 찾지 못해 랜덤박스 블록의 유료 뽑기 기능이 비활성화됩니다 (비용 0원 블록만 동작).");
        }
        return available;
    }

    // ==========================================
    // 📦 1. 상자 편집창 닫을 때 자동으로 저장 / 스피너 닫힘 처리
    // ==========================================
    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        String title = event.getView().getTitle();

        if (title.startsWith(RandomBoxSpinManager.TITLE_PREFIX)) {
            spinManager.handleClose((Player) event.getPlayer(), event.getInventory());
            return;
        }

        if (!title.startsWith("§0[랜덤상자 수정] ")) return;

        String boxName = title.replace("§0[랜덤상자 수정] ", "");
        Player player = (Player) event.getPlayer();
        List<ItemStack> contents = Arrays.stream(event.getInventory().getContents())
                .filter(item -> item != null && item.getType() != Material.AIR).toList();
        if (!boxManager.setItems(boxName, contents.stream().filter(RandomBoxManager::isAllowed).toList())) {
            player.sendMessage("§c[랜덤상자] " + boxName + " 상자가 그사이 지워져 저장하지 않았습니다.");
            return;
        }
        player.sendMessage("§a[랜덤상자] " + boxName + " 상자의 구성품 변경사항이 저장되었습니다.");
        List<ItemStack> refused = contents.stream().filter(item -> !RandomBoxManager.isAllowed(item)).toList();
        if (refused.isEmpty()) return;
        refused.forEach(item -> ItemGiver.give(player, item, ORIGIN));
        player.sendMessage("§e[랜덤상자] 소모품과 꾸미기 아이템만 넣을 수 있어서, 장비와 재료, 룬, 인챈트 책 " + refused.size() + "칸은 돌려드렸습니다.");
    }

    // ==========================================
    // 🎡 2. 스피너 GUI 클릭 처리 (중앙 슬롯만 유효, 나머지 전부 취소)
    // ==========================================
    @EventHandler
    public void onSpinInventoryClick(InventoryClickEvent event) {
        Inventory topInv = event.getView().getTopInventory();
        if (!spinManager.isSpinInventory(topInv)) return;

        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player)) return;
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(topInv)) return;

        spinManager.handleClick((Player) event.getWhoClicked(), event.getRawSlot(), topInv);
    }

    // ==========================================
    // 🎉 3-A. 등록된 블록 우클릭 → 결제 후 스피너 GUI 오픈
    // ==========================================
    @EventHandler
    public void onBlockInteract(PlayerInteractEvent event) {
        // ★ 보조 손 이벤트 무시 (두 번 실행 방지)
        if (event.getHand() != EquipmentSlot.HAND) return;

        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getClickedBlock() == null) return;

        RandomBoxBlockManager.BlockData data = blockManager.getBlockData(event.getClickedBlock());
        if (data == null) return;

        event.setCancelled(true);
        Player player = event.getPlayer();

        if (spinManager.isSpinning(player.getUniqueId())) {
            player.sendMessage("§c[!] 이미 뽑기를 진행 중입니다.");
            return;
        }

        // 돈을 빼기 전에 상자가 비었는지 먼저 확인한다.
        if (boxManager.getItems(data.boxName).isEmpty()) {
            player.sendMessage("§c[!] 이 랜덤상자는 비어있습니다. 관리자에게 문의하세요.");
            return;
        }

        if (data.cost > 0) {
            if (!bankAvailable) {
                player.sendMessage("§c[!] 결제 시스템을 사용할 수 없어 이 뽑기 블록은 현재 이용할 수 없습니다.");
                return;
            }

            BankManager bankManager = BankSystem.getInstance().getBankManager();
            long balance = bankManager.getMoney(player.getUniqueId());

            if (balance < data.cost) {
                player.sendMessage("§c[!] 잔액이 부족합니다. (필요 금액: " + data.cost + "원, 보유: " + balance + "원)");
                return;
            }

            bankManager.withdraw(player.getUniqueId(), data.cost);
            bankManager.saveBank();
            player.sendMessage("§7[뽑기] " + data.cost + "원을 지불했습니다.");
        }

        spinManager.openSpin(player, data.boxName);
    }

    // ==========================================
    // 🎉 3-B. 기존 방식: 아이템형 랜덤상자 우클릭 사용 시 즉시 뽑기
    // ==========================================
    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = event.getItem();
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) return;

        String boxName = item.getItemMeta().getPersistentDataContainer().get(boxManager.getBoxKey(), PersistentDataType.STRING);
        if (boxName == null) return;

        event.setCancelled(true);
        Player player = event.getPlayer();

        ItemStack reward = boxManager.draw(boxName);
        if (reward == null) {
            player.sendMessage("§c[!] 이 랜덤상자는 비어있습니다. 관리자에게 문의하세요.");
            return;
        }

        item.setAmount(item.getAmount() - 1);

        if (ItemGiver.give(player, reward, ORIGIN)) {
            player.sendMessage("§c[!] 인벤토리가 가득 차서 들어가지 못한 보상이 바닥에 떨어졌습니다!");
        } else {
            player.sendMessage("§6[🎁] §f랜덤상자를 열어 " + (reward.hasItemMeta() && reward.getItemMeta().hasDisplayName() ? reward.getItemMeta().getDisplayName() : "§b" + reward.getType().name()) + "§f을(를) 획득했습니다!");
        }

        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.5f);
    }
}