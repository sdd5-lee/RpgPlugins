package org.Economy.economyShop.shop;

import org.Economy.economyCorePlugin.EconomyCorePlugin;
import org.Economy.economyCorePlugin.EconomyManager;
import org.Economy.economyShop.EconomyShopPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

public class ShopListener implements Listener {
    private final EconomyShopPlugin plugin;

    public ShopListener(EconomyShopPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        // 💡 [버그 수정] title 문자열이 아니라 실제 클릭된 Inventory 객체로 어느 상점인지 식별한다.
        // (상점을 복사해서 title이 같은 상점이 여러 개 있으면, title로는 둘을 구분할 수 없어서
        //  한쪽 상점에서 판매하면 다른 쪽 상점의 데이터가 꼬이는 문제가 있었음)
        Inventory topInv = event.getView().getTopInventory();
        String shopId = plugin.getShopManager().getShopIdByInventory(topInv);
        if (shopId == null) return;

        event.setCancelled(true);

        if (event.getCurrentItem() == null) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;

        int slot = event.getRawSlot();
        ShopItemData data = plugin.getShopManager().getItemData(shopId, slot);
        if (data == null) return;

        EconomyManager eco = EconomyCorePlugin.getInstance().getEconomyManager();
        ItemStack pureTargetItem = Base64Util.itemStackFromBase64(data.getBase64());
        if (pureTargetItem == null) return;

        // ==========================================
        // 🟢 좌클릭: 구매 (쉬프트 64개 지원)
        // ==========================================
        if (event.isLeftClick()) {
            if (data.getBuyPrice() == 0) {
                player.sendMessage("§c이 상품은 현재 구매할 수 없습니다.");
                return;
            }
            if (data.getStock() == 0) {
                player.sendMessage("§c이 상품의 서버 재고가 모두 소진되었습니다.");
                return;
            }

            int amountToBuy = event.isShiftClick() ? 64 : 1;

            if (data.getStock() < 9999 && amountToBuy > data.getStock()) {
                amountToBuy = (int) data.getStock();
            }

            // 🔗 연동된 아이템의 재고도 함께 소모되므로, 연동 대상의 남은 재고만큼으로도 상한을 제한
            ShopItemData linkedData = getLinkedData(shopId, data);
            if (linkedData != null && !linkedData.isInfiniteStock() && data.getLinkedAmount() > 0) {
                long maxByLinked = linkedData.getStock() / data.getLinkedAmount();
                if (amountToBuy > maxByLinked) amountToBuy = (int) maxByLinked;
            }

            if (amountToBuy <= 0) {
                player.sendMessage("§c연동된 상품(" + data.getLinkedItemName() + ")의 재고가 부족하여 구매할 수 없습니다.");
                return;
            }

            long totalCost = data.getBuyPrice() * amountToBuy;

            if (eco.processPayment(player, totalCost, "상점 구매")) {
                ItemStack giveItem = pureTargetItem.clone();
                giveItem.setAmount(amountToBuy);

                // 💡 [버그 수정] 인벤토리가 꽉 찼을 때 남은 아이템을 바닥에 드랍
                java.util.HashMap<Integer, ItemStack> leftOvers = player.getInventory().addItem(giveItem);
                if (!leftOvers.isEmpty()) {
                    for (ItemStack dropItem : leftOvers.values()) {
                        player.getWorld().dropItem(player.getLocation(), dropItem);
                    }
                    player.sendMessage("§c[!] 인벤토리 공간이 부족하여 남은 아이템이 바닥에 떨어졌습니다!");
                } else {
                    player.sendMessage("§a구매 완료! (" + amountToBuy + "개 / -" + totalCost + "원)");
                }

                data.buyItem(amountToBuy);
                plugin.getShopManager().syncItemData(shopId, slot, data, event.getInventory());
                applyLinkedEffect(shopId, data, amountToBuy, true, event.getInventory());
            } else {
                player.sendMessage("§c잔액이 부족합니다.");
            }
        }
        // ==========================================
        // 🔴 우클릭: 판매 (쉬프트 모두 판매 지원)
        // ==========================================
        else if (event.isRightClick()) {
            if (data.getSellPrice() == 0) {
                player.sendMessage("§c이 상품은 상점에 판매할 수 없습니다.");
                return;
            }
            if (data.getSalesLimit() == 0) {
                player.sendMessage("§c이 상품의 서버 매입 한도가 초과되었습니다.");
                return;
            }

            int amountToSell = 0;

            if (event.isShiftClick()) {
                for (ItemStack invItem : player.getInventory().getContents()) {
                    if (invItem != null && invItem.isSimilar(pureTargetItem)) {
                        amountToSell += invItem.getAmount();
                    }
                }
            } else {
                amountToSell = 1;
            }

            if (amountToSell == 0 || !player.getInventory().containsAtLeast(pureTargetItem, 1)) {
                player.sendMessage("§c인벤토리에 판매할 아이템이 없습니다.");
                return;
            }

            // 💡 [핵심] 팔려는 양이 상점의 매입 한도보다 많으면, 한도까지만 팔도록 보정
            if (data.getSalesLimit() < 9999 && amountToSell > data.getSalesLimit()) {
                amountToSell = (int) data.getSalesLimit();
            }

            // 🔗 연동된 아이템의 매입한도도 함께 소모되므로, 연동 대상의 남은 한도만큼으로도 상한을 제한
            // (🪣 공유 매입한도 풀 상품은 data.getSalesLimit()이 이미 풀 기준으로 계산되어 있으므로 이 체크는 건너뜀)
            if (!data.hasPool()) {
                ShopItemData linkedSellData = getLinkedData(shopId, data);
                if (linkedSellData != null && !linkedSellData.isInfiniteSalesLimit() && data.getLinkedAmount() > 0) {
                    long maxByLinked = linkedSellData.getSalesLimit() / data.getLinkedAmount();
                    if (amountToSell > maxByLinked) amountToSell = (int) maxByLinked;
                }
            }

            if (amountToSell <= 0) {
                player.sendMessage("§c" + (data.hasPool() ? "공유 매입한도" : "연동된 상품(" + data.getLinkedItemName() + ")의 매입 한도") + "가 초과되어 판매할 수 없습니다.");
                return;
            }

            // 인벤토리에 보정된 개수만큼 진짜로 들고 있는지 최종 확인
            if (player.getInventory().containsAtLeast(pureTargetItem, amountToSell)) {
                ItemStack removeItem = pureTargetItem.clone();
                removeItem.setAmount(amountToSell);
                player.getInventory().removeItem(removeItem);

                long totalRevenue = data.getSellPrice() * amountToSell;
                eco.deposit(player.getUniqueId(), totalRevenue);
                player.sendMessage("§a판매 완료! (" + amountToSell + "개 / +" + totalRevenue + "원)");

                // 💡 데이터 차감 및 실시간 새로고침
                if (data.hasPool()) {
                    data.restockOnly(amountToSell); // 재고(구매재고)는 독립적으로 그대로 증가
                    plugin.getShopManager().consumePool(shopId, data.getPoolId(),
                            (long) amountToSell * data.getPoolUnitsPerItem(), event.getInventory()); // 매입한도 풀 소모 + 동기화
                } else {
                    data.sellItem(amountToSell);
                    plugin.getShopManager().syncItemData(shopId, slot, data, event.getInventory());
                    applyLinkedEffect(shopId, data, amountToSell, false, event.getInventory());
                }
            }
        }
    }

    // ==========================================
    // 🔗 연동 아이템 조회 및 효과 전파
    // ==========================================
    private ShopItemData getLinkedData(String shopId, ShopItemData data) {
        if (data.getLinkedItemName() == null) return null;
        Integer linkedSlot = plugin.getShopManager().findSlotByItemName(shopId, data.getLinkedItemName());
        if (linkedSlot == null) return null;
        return plugin.getShopManager().getItemData(shopId, linkedSlot);
    }

    private void applyLinkedEffect(String shopId, ShopItemData data, int amount, boolean isBuy, Inventory inv) {
        if (!data.hasLink()) return;

        Integer linkedSlot = plugin.getShopManager().findSlotByItemName(shopId, data.getLinkedItemName());
        if (linkedSlot == null) return;

        ShopItemData linkedData = plugin.getShopManager().getItemData(shopId, linkedSlot);
        if (linkedData == null) return;

        long linkedTotal = (long) amount * data.getLinkedAmount();
        if (isBuy) {
            linkedData.buyItem(linkedTotal);
        } else {
            linkedData.sellItem(linkedTotal);
        }

        // 연동된 슬롯이 같은 GUI 안에 있다면(대부분의 경우) inv에도 반영되도록 함께 동기화
        plugin.getShopManager().syncItemData(shopId, linkedSlot, linkedData, inv);
    }
}