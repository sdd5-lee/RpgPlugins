package org.Economy.economyShop.shop;

import org.Economy.economyCorePlugin.EconomyCorePlugin;
import org.Economy.economyCorePlugin.EconomyManager;
import org.Economy.economyShop.EconomyShopPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

public class ShopListener implements Listener {

    private static final int BULK = 64;
    private static final long OFFER_MILLIS = 5000;

    /** 거래하는 상품 하나. */
    private record Product(String shopId, int slot, ShopItemData data, Inventory inventory) {
    }

    /** 유저가 한 번 눌러 둔 장비. 같은 장비를 한 번 더 누르면 판다. */
    private record Offer(int slot, ItemStack item, long until) {
        boolean matches(int slot, ItemStack item) {
            return this.slot == slot && this.item.equals(item) && System.currentTimeMillis() <= until;
        }
    }

    private final EconomyShopPlugin plugin;
    private final Map<UUID, Offer> offers = new HashMap<>();

    public ShopListener(EconomyShopPlugin plugin) {
        this.plugin = plugin;
    }

    private ShopManager shops() {
        return plugin.getShopManager();
    }

    private static EconomyManager economy() {
        return EconomyCorePlugin.getInstance().getEconomyManager();
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        // 💡 [버그 수정] title 문자열이 아니라 실제 클릭된 Inventory 객체로 어느 상점인지 식별한다.
        // (상점을 복사해서 title이 같은 상점이 여러 개 있으면, title로는 둘을 구분할 수 없어서
        //  한쪽 상점에서 판매하면 다른 쪽 상점의 데이터가 꼬이는 문제가 있었음)
        Inventory topInv = event.getView().getTopInventory();
        String shopId = shops().getShopIdByInventory(topInv);
        if (shopId == null) return;

        event.setCancelled(true);

        if (event.getClickedInventory() == null) return;
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClick() == ClickType.DOUBLE_CLICK) return; // 앞의 클릭 두 번에 이어 한 번 더 들어온다

        if (event.getClickedInventory() != topInv) {
            if (event.isRightClick()) sellChosen(player, shopId, event.getSlot(), topInv);
            return;
        }
        int slot = event.getRawSlot();
        ShopItemData data = shops().getItemData(shopId, slot);
        if (data == null) return;

        Product product = new Product(shopId, slot, data, topInv);
        if (event.isLeftClick()) buy(player, product, event.isShiftClick());
        else if (event.isRightClick()) sell(player, product, event.isShiftClick());
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (shops().getShopIdByInventory(event.getView().getTopInventory()) != null) event.setCancelled(true);
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        offers.remove(event.getPlayer().getUniqueId());
    }

    // ==========================================
    // 🟢 좌클릭: 구매 (쉬프트 64개 지원)
    // ==========================================
    private void buy(Player player, Product product, boolean bulk) {
        ShopItemData data = product.data();
        if (data.getBuyPrice() == 0) {
            player.sendMessage("§c이 상품은 현재 구매할 수 없습니다.");
            return;
        }
        String refusal = shops().getRefusal(data);
        if (refusal != null) {
            player.sendMessage("§c" + refusal);
            return;
        }
        if (data.getStock() == 0) {
            player.sendMessage("§c이 상품의 서버 재고가 모두 소진되었습니다.");
            return;
        }

        // 검이나 갑옷처럼 겹치지 않는 아이템은 한 번에 하나씩 판다
        ItemStack icon = shops().getIcon(data);
        long amountToBuy = bulk && icon != null && icon.getMaxStackSize() > 1 ? BULK : 1;
        if (!data.isInfiniteStock()) amountToBuy = Math.min(amountToBuy, data.getStock());

        // 🔗 연동된 아이템의 재고도 함께 소모되므로, 연동 대상의 남은 재고만큼으로도 상한을 제한
        ShopItemData linkedData = getLinkedData(product.shopId(), data);
        if (linkedData != null && !linkedData.isInfiniteStock() && data.getLinkedAmount() > 0) {
            amountToBuy = Math.min(amountToBuy, linkedData.getStock() / data.getLinkedAmount());
        }
        if (amountToBuy <= 0) {
            player.sendMessage("§c연동된 상품(" + data.getLinkedItemName() + ")의 재고가 부족하여 구매할 수 없습니다.");
            return;
        }

        int amount = (int) amountToBuy;
        List<ItemStack> goods = shops().createGoods(data, amount);
        if (goods.isEmpty()) return;
        long totalCost = data.getBuyPrice() * amount;
        if (!economy().processPayment(player, totalCost, "상점 구매")) {
            player.sendMessage("§c잔액이 부족합니다.");
            return;
        }
        shops().give(player, goods);
        player.sendMessage("§a구매 완료! (" + amount + "개 / -" + totalCost + "원)");

        data.buyItem(amount);
        shops().syncItemData(product.shopId(), product.slot(), data, product.inventory());
        applyLinkedEffect(product.shopId(), data, amount, true, product.inventory());
    }

    // ==========================================
    // 🔴 우클릭: 판매 (쉬프트 모두 판매 지원)
    // ==========================================
    private void sell(Player player, Product product, boolean all) {
        ShopItemData data = product.data();
        if (data.getSellPrice() == 0) {
            player.sendMessage("§c이 상품은 상점에 판매할 수 없습니다.");
            return;
        }
        if (shops().isEquipment(data)) {
            // 옵션이 하나마다 달라서 상점이 고르면 좋은 것이 팔릴 수 있다
            player.sendMessage("§e아래 내 인벤토리에서 팔 장비를 오른쪽 클릭하세요.");
            return;
        }
        long limit = getSellLimit(player, product);
        if (limit <= 0) return;

        // 입고 있는 것과 보조 손에 든 것은 팔지 않는다
        ItemStack[] contents = player.getInventory().getStorageContents();
        Predicate<ItemStack> matcher = shops().matcher(data);
        long owned = 0;
        for (ItemStack item : contents) {
            if (item != null && matcher.test(item)) owned += item.getAmount();
        }
        if (owned == 0) {
            player.sendMessage("§c인벤토리에 판매할 아이템이 없습니다.");
            return;
        }

        int amount = (int) Math.min(limit, all ? owned : 1);
        int left = amount;
        for (int slot = 0; slot < contents.length && left > 0; slot++) {
            ItemStack item = contents[slot];
            if (item == null || !matcher.test(item)) continue;
            int taken = Math.min(left, item.getAmount());
            left -= taken;
            item.setAmount(item.getAmount() - taken);
            player.getInventory().setItem(slot, item.getAmount() == 0 ? null : item);
        }
        settle(player, product, amount);
    }

    /** 아래 자기 인벤토리에서 고른 장비를 판다. 잘못 눌러 팔지 않게 같은 장비를 두 번 눌러야 한다. */
    private void sellChosen(Player player, String shopId, int slot, Inventory inventory) {
        ItemStack item = player.getInventory().getItem(slot);
        if (item == null) return;
        Product product = findEquipment(shopId, item, inventory);
        if (product == null) return;
        if (shops().isBound(item)) {
            player.sendMessage("§c거래할 수 없는 장비라서 팔 수 없습니다.");
            return;
        }
        if (getSellLimit(player, product) <= 0) return;

        Offer offer = offers.remove(player.getUniqueId());
        if (offer == null || !offer.matches(slot, item)) {
            offers.put(player.getUniqueId(), new Offer(slot, item.clone(), System.currentTimeMillis() + OFFER_MILLIS));
            player.sendMessage("§e" + item.getItemMeta().getDisplayName() + "§e을(를) " + product.data().getSellPrice() + "원에 팔려면 한 번 더 오른쪽 클릭하세요.");
            return;
        }
        player.getInventory().setItem(slot, null);
        settle(player, product, 1);
    }

    /** 이 장비를 사들이는 상품. 없으면 null. */
    private Product findEquipment(String shopId, ItemStack item, Inventory inventory) {
        for (Map.Entry<Integer, ShopItemData> entry : shops().getSlotDataMap(shopId).entrySet()) {
            ShopItemData data = entry.getValue();
            if (data.getSellPrice() > 0 && shops().isEquipment(data) && shops().matcher(data).test(item)) {
                return new Product(shopId, entry.getKey(), data, inventory);
            }
        }
        return null;
    }

    /** 지금 사들일 수 있는 개수. 0이면 이유를 알린 뒤다. */
    private long getSellLimit(Player player, Product product) {
        ShopItemData data = product.data();
        if (data.getSalesLimit() == 0) {
            player.sendMessage("§c이 상품의 서버 매입 한도가 초과되었습니다.");
            return 0;
        }
        long limit = data.isInfiniteSalesLimit() ? Integer.MAX_VALUE : data.getSalesLimit();

        // 🔗 연동된 아이템의 매입한도도 함께 소모되므로, 연동 대상의 남은 한도만큼으로도 상한을 제한
        // (🪣 공유 매입한도 풀 상품은 data.getSalesLimit()이 이미 풀 기준으로 계산되어 있으므로 이 체크는 건너뜀)
        if (!data.hasPool()) {
            ShopItemData linkedData = getLinkedData(product.shopId(), data);
            if (linkedData != null && !linkedData.isInfiniteSalesLimit() && data.getLinkedAmount() > 0) {
                limit = Math.min(limit, linkedData.getSalesLimit() / data.getLinkedAmount());
            }
        }
        if (limit <= 0) player.sendMessage("§c연동된 상품(" + data.getLinkedItemName() + ")의 매입 한도가 초과되어 판매할 수 없습니다.");
        return limit;
    }

    /** 아이템을 가져온 뒤에 돈을 주고, 재고와 한도를 고친다. */
    private void settle(Player player, Product product, int amount) {
        ShopItemData data = product.data();
        long totalRevenue = data.getSellPrice() * amount;
        economy().deposit(player.getUniqueId(), totalRevenue);
        player.sendMessage("§a판매 완료! (" + amount + "개 / +" + totalRevenue + "원)");

        if (data.hasPool()) {
            data.restockOnly(amount); // 재고(구매재고)는 독립적으로 그대로 증가
            shops().consumePool(product.shopId(), data.getPoolId(), amount * data.getPoolUnitsPerItem(), product.inventory()); // 매입한도 풀 소모 + 동기화
        } else {
            data.sellItem(amount);
            shops().syncItemData(product.shopId(), product.slot(), data, product.inventory());
            applyLinkedEffect(product.shopId(), data, amount, false, product.inventory());
        }
    }

    // ==========================================
    // 🔗 연동 아이템 조회 및 효과 전파
    // ==========================================
    private ShopItemData getLinkedData(String shopId, ShopItemData data) {
        if (data.getLinkedItemName() == null) return null;
        Integer linkedSlot = shops().findSlotByItemName(shopId, data.getLinkedItemName());
        if (linkedSlot == null) return null;
        return shops().getItemData(shopId, linkedSlot);
    }

    private void applyLinkedEffect(String shopId, ShopItemData data, int amount, boolean isBuy, Inventory inv) {
        if (!data.hasLink()) return;

        Integer linkedSlot = shops().findSlotByItemName(shopId, data.getLinkedItemName());
        if (linkedSlot == null) return;

        ShopItemData linkedData = shops().getItemData(shopId, linkedSlot);
        if (linkedData == null) return;

        long linkedTotal = (long) amount * data.getLinkedAmount();
        if (isBuy) {
            linkedData.buyItem(linkedTotal);
        } else {
            linkedData.sellItem(linkedTotal);
        }

        // 연동된 슬롯이 같은 GUI 안에 있다면(대부분의 경우) inv에도 반영되도록 함께 동기화
        shops().syncItemData(shopId, linkedSlot, linkedData, inv);
    }
}
