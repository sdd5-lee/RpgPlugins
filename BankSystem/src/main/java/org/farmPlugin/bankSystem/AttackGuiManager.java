package org.farmPlugin.bankSystem;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

public class AttackGuiManager implements Listener {

    private static final int SIZE = 54;
    private static final int SLOT_SELECTED_INDICATOR = 48;
    private static final int SLOT_CONFIRM = 49;
    private static final int SLOT_CANCEL = 50;
    private static final int HEAD_SLOT_LIMIT = 45; // 0~44, 5줄

    // 배수 범위(-0.5~2.0)와 상한(200만원)은 AttackSettings에서 공용으로 관리합니다.

    private final BankManager bankManager;
    private final NamespacedKey attackKey;
    private final NamespacedKey targetKey;

    // GUI를 보고 있는 플레이어 -> 현재 선택된 대상 UUID
    private final Map<UUID, UUID> selectedTarget = new HashMap<>();

    // 금액 입력을 기다리는 플레이어 -> 입력받은 금액으로 실행할 로직(콜백)
    private final Map<UUID, Consumer<Long>> amountInputQueue = new HashMap<>();

    public AttackGuiManager(BankManager bankManager) {
        this.bankManager = bankManager;
        this.attackKey = new NamespacedKey(BankSystem.getInstance(), "attack_ticket_amount");
        this.targetKey = new NamespacedKey(BankSystem.getInstance(), "attack_ticket_target");
    }

    public void requestAmountInput(UUID uuid, Consumer<Long> action) {
        amountInputQueue.put(uuid, action);
    }

    public void openTargetSelection(Player viewer) {
        AttackGuiHolder holder = new AttackGuiHolder(viewer.getUniqueId());
        Inventory gui = Bukkit.createInventory(holder, SIZE, "§c공격 대상을 선택하세요");
        holder.setInventory(gui);

        ItemStack filler = namedItem(Material.GRAY_STAINED_GLASS_PANE, " ", null);
        for (int i = 0; i < SIZE; i++) {
            gui.setItem(i, filler);
        }

        int slot = 0;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (slot >= HEAD_SLOT_LIMIT) break;
            if (AttackSettings.isExcludeOps() && online.isOp()) continue;
            if (AttackSettings.isExcludedTarget(online.getUniqueId())) continue;
            gui.setItem(slot, headOf(online));
            slot++;
        }

        selectedTarget.remove(viewer.getUniqueId());
        refreshControlRow(gui, null);

        viewer.openInventory(gui);
    }

    private void refreshControlRow(Inventory gui, OfflinePlayer selected) {
        if (selected == null) {
            gui.setItem(SLOT_SELECTED_INDICATOR, namedItem(Material.PAPER, "§7선택된 대상: §f없음", null));
            gui.setItem(SLOT_CONFIRM, namedItem(Material.GRAY_DYE, "§7대상을 먼저 선택하세요", null));
        } else {
            gui.setItem(SLOT_SELECTED_INDICATOR, namedItem(Material.PAPER, "§e선택된 대상: §f" + selected.getName(), null));
            gui.setItem(SLOT_CONFIRM, namedItem(Material.RED_DYE, "§c§l공격!",
                    List.of("§f클릭하면 채팅으로 금액을 입력합니다.")));
        }
        gui.setItem(SLOT_CANCEL, namedItem(Material.BARRIER, "§7취소 (닫기)", null));
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof AttackGuiHolder holder)) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player viewer)) return;
        if (!viewer.getUniqueId().equals(holder.getViewerUuid())) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        int slot = event.getRawSlot();

        if (slot == SLOT_CANCEL) {
            viewer.closeInventory();
            return;
        }

        if (slot == SLOT_CONFIRM) {
            UUID targetUuid = selectedTarget.get(viewer.getUniqueId());
            if (targetUuid == null) {
                viewer.sendMessage("§c먼저 공격할 대상을 선택하세요.");
                return;
            }
            selectedTarget.remove(viewer.getUniqueId());
            viewer.closeInventory();
            proceedToAmountInput(viewer, targetUuid, Bukkit.getOfflinePlayer(targetUuid));
            return;
        }

        if (clicked.getType() != Material.PLAYER_HEAD || !(clicked.getItemMeta() instanceof SkullMeta skullMeta)) {
            return;
        }
        OfflinePlayer owner = skullMeta.getOwningPlayer();
        if (owner == null) return;

        selectedTarget.put(viewer.getUniqueId(), owner.getUniqueId());
        refreshControlRow(event.getInventory(), owner);
    }

    // 대상이 확정된 후(GUI 선택 또는 닉네임 직접입력) 공통으로 실행되는 금액 입력 단계
    private void proceedToAmountInput(Player viewer, UUID targetUuid, OfflinePlayer target) {
        // [수정됨] 오피는 쿨타임 체크를 건너뜁니다
        if (!viewer.isOp() && AttackSettings.isTargetedDrawOnCooldown(viewer.getUniqueId())) {
            viewer.sendMessage("§c지정 공격권은 §e"
                    + AttackSettings.formatRemaining(AttackSettings.getTargetedDrawRemainingSeconds(viewer.getUniqueId()))
                    + "§c 후에 다시 발급받을 수 있습니다. (쿨타임 5분)");
            return;
        }

        viewer.sendMessage("§8=================================");
        viewer.sendMessage("§c[공격권 발급] §e" + target.getName() + "§f 대상, 채팅에 §f지불할 금액§f을 입력하세요!");
        viewer.sendMessage("§7(입력한 금액만큼 본인 잔액에서 차감되며,");
        viewer.sendMessage("§7 -50%~+200% 사이의 무작위 배수가 적용되어 최종 위력이 정해집니다)");
        viewer.sendMessage("§7(취소하시려면 '취소'라고 입력하세요)");
        viewer.sendMessage("§8=================================");

        // 금액 입력 시 실행될 람다식(클로저) 등록
        requestAmountInput(viewer.getUniqueId(), (rawAmount) -> {
            Bukkit.getScheduler().runTask(BankSystem.getInstance(), () -> {
                long amount = rawAmount;
                // [수정됨] 지불 금액 상한(MAX_ATTACK_AMOUNT) 캡 제거 - 잔액이 허용하는 한 제한 없이 지불 가능

                long balance = bankManager.getMoney(viewer.getUniqueId());

                if (balance < amount) {
                    viewer.sendMessage("§c잔액이 부족합니다. (보유: " + formatMoneyShort(balance)
                            + "원 / 필요: " + formatMoneyShort(amount) + "원)");
                    viewer.sendMessage("§c공격권 발급이 취소되었습니다.");
                    return;
                }

                bankManager.withdraw(viewer.getUniqueId(), amount);

                double multiplier = AttackSettings.rollMultiplier();
                long finalAmount = AttackSettings.applyMultiplier(amount, multiplier);

                ItemStack ticket = createAttackTicketItem(finalAmount, targetUuid, target.getName());
                BankCommand.giveTicket(viewer, ticket);
                AttackSettings.markTargetedDrawn(viewer.getUniqueId());
                TicketPurchaseLog.record(viewer.getUniqueId(), "지정", amount, finalAmount);

                String multiplierText = String.format("%.2f", multiplier);
                String sign = multiplier >= 0 ? "§a+" : "§c";
                viewer.sendMessage("§8=================================");
                viewer.sendMessage("§7지불한 금액: §f" + formatMoneyShort(amount) + "원");
                viewer.sendMessage("§7적용된 배수: " + sign + multiplierText + "§7배");
                viewer.sendMessage("§e최종 공격권 위력: §f" + formatMoneyShort(finalAmount) + "원");
                viewer.sendMessage("§a" + target.getName() + "§a님을 대상으로 하는 공격권을 발급했습니다!");
                viewer.sendMessage("§8=================================");
            });
        });
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (event.getInventory().getHolder() instanceof AttackGuiHolder holder) {
            // 공격 확정 없이 그냥 닫은 경우 선택 상태 정리
            selectedTarget.remove(holder.getViewerUuid());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();

        if (amountInputQueue.containsKey(player.getUniqueId())) {
            event.setCancelled(true);
            String message = event.getMessage().trim();

            if (message.equalsIgnoreCase("취소")) {
                amountInputQueue.remove(player.getUniqueId());
                player.sendMessage("§c작업이 취소되었습니다.");
                return;
            }

            long amount;
            try {
                amount = Long.parseLong(message);
            } catch (NumberFormatException e) {
                player.sendMessage("§c숫자만 입력하세요. (취소하려면 '취소' 입력)");
                return;
            }

            if (amount <= 0) {
                player.sendMessage("§c금액은 1원 이상이어야 합니다. (취소하려면 '취소' 입력)");
                return;
            }

            // 대기열에서 제거함과 동시에, 등록되어 있던 람다식에 amount를 넘겨서 실행!
            amountInputQueue.remove(player.getUniqueId()).accept(amount);
        }
    }

    private ItemStack headOf(Player online) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        if (meta != null) {
            meta.setOwningPlayer(online);
            meta.setDisplayName("§e" + online.getName());
            meta.setLore(List.of("§7클릭해서 공격 대상으로 선택"));
            head.setItemMeta(meta);
        }
        return head;
    }

    private ItemStack namedItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (lore != null) meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack createAttackTicketItem(long amount, UUID targetUuid, String targetName) {
        ItemStack ticket = new ItemStack(Material.PAPER);
        ItemMeta meta = ticket.getItemMeta();
        if (meta != null) {
            meta.getPersistentDataContainer().set(attackKey, PersistentDataType.LONG, amount);
            meta.getPersistentDataContainer().set(targetKey, PersistentDataType.STRING, targetUuid.toString());

            meta.setDisplayName("§c§l[ 자산 공격권 ]");
            List<String> lore = new ArrayList<>();
            lore.add("§8§m------------------------");
            lore.add("§7우클릭 시 아래 대상의 자산을 즉시 공격합니다.");
            lore.add("§e대상: §f" + (targetName != null ? targetName : "알 수 없음"));
            lore.add("");
            lore.add("§c차감 타격액: §f" + formatMoneyShort(amount) + "원");
            lore.add("§8§m------------------------");
            meta.setLore(lore);

            ticket.setItemMeta(meta);
        }
        return ticket;
    }

    private String formatMoneyShort(long amount) {
        return String.format("%,d", amount);
    }
}