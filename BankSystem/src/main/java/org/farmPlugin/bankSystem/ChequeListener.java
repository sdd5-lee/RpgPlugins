package org.farmPlugin.bankSystem;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public class ChequeListener implements Listener {
    private final BankManager bankManager;
    private final NamespacedKey amountKey;

    public ChequeListener(BankManager bankManager) {
        this.bankManager = bankManager;
        this.amountKey = new NamespacedKey(BankSystem.getInstance(), "cheque_amount");
    }

    @EventHandler
    public void onChequeUse(PlayerInteractEvent event) {
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
            return;
        }

        Player player = event.getPlayer();
        Action action = event.getAction();

        if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            ItemStack item = event.getItem();

            if (item != null && item.getType() != Material.AIR && item.hasItemMeta()) {
                ItemMeta meta = item.getItemMeta();

                if (meta.getPersistentDataContainer().has(amountKey, PersistentDataType.LONG)) {
                    event.setCancelled(true);

                    long singleAmount = meta.getPersistentDataContainer().get(amountKey, PersistentDataType.LONG);

                    long totalAmount = singleAmount;
                    int consumeAmount = 1;
                    if (player.isSneaking()) {
                        consumeAmount = item.getAmount();
                        totalAmount = singleAmount * consumeAmount;
                    }

                    bankManager.addMoney(player.getUniqueId(), totalAmount);

                    String formattedAmount = formatMoneyShort(totalAmount);
                    if (consumeAmount > 1) {
                        player.sendMessage("§a성공적으로 수표 " + consumeAmount + "장을 사용하여 총 §f" + formattedAmount + "원§a을 입금했습니다!");
                    } else {
                        player.sendMessage("§a성공적으로 §f" + formattedAmount + "원§a을 입금했습니다!");
                    }

                    item.setAmount(item.getAmount() - consumeAmount);
                }
            }
        }
    }
    private String formatMoneyShort(long amount) {
        if (amount >= 1_000_000_000_000L) {
            return String.format("%.1f조", amount / 1_000_000_000_000.0).replace(".0조", "조");
        } else if (amount >= 100_000_000L) {
            return String.format("%.1f억", amount / 100_000_000.0).replace(".0억", "억");
        } else if (amount >= 10_000L) {
            return String.format("%.1f만", amount / 10_000.0).replace(".0만", "만");
        }
        return String.format("%,d", amount);
    }
}