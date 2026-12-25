package org.Economy.economyShop.shop;

import org.Economy.economyShop.EconomyShopPlugin;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ShopSettingsManager {

    public enum InputType {
        BUY_PRICE, BUY_STOCK, SELL_PRICE, SELL_LIMIT, REGISTER_ITEM, LINK_SET, POOL_SET, ITEM_DELETE
    }

    public static class Session {
        String shopId;
        String title;
        Inventory mainInventory;
        Inventory detailInventory;
        Integer editingSlot;
        String editingItemName;
        InputType pendingInput;
        boolean transitioning;

        // 상품 등록을 위한 임시 저장소
        ItemStack registeringItem;
        Integer registeringSlot;

        Session(String shopId, String title) {
            this.shopId = shopId;
            this.title = title;
        }
    }

    private static final int DETAIL_SIZE = 27;
    private static final int SLOT_BUY = 11;
    private static final int SLOT_PREVIEW = 13;
    private static final int SLOT_SELL = 15;
    private static final int SLOT_LINK = 17;
    private static final int SLOT_POOL = 20;
    private static final int SLOT_DELETE = 24;
    private static final int SLOT_BACK = 22;

    private final EconomyShopPlugin plugin;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    public ShopSettingsManager(EconomyShopPlugin plugin) {
        this.plugin = plugin;
    }

    public Session getSession(UUID playerId) {
        return sessions.get(playerId);
    }

    public void removeSession(UUID playerId) {
        sessions.remove(playerId);
    }

    public boolean hasPendingInput(UUID playerId) {
        Session s = sessions.get(playerId);
        return s != null && s.pendingInput != null;
    }

    // ==========================================
    // 🛠 메인 설정 UI
    // ==========================================
    public boolean openMainSettingsUI(Player player, String shopId) {
        ShopManager shopManager = plugin.getShopManager();
        Inventory original = shopManager.getShopInventory(shopId);
        String title = shopManager.getShopTitleById(shopId);
        if (original == null || title == null) return false;

        Map<Integer, ShopItemData> slotData = shopManager.getSlotDataMap(shopId);

        Inventory settingsInv = Bukkit.createInventory(null, original.getSize(), "§4[상점설정] §f" + title);

        ItemStack emptySlotItem = paneItem(Material.WHITE_STAINED_GLASS_PANE, "§f[ 빈 칸 ] §7- 아이템을 마우스로 집어 이곳을 클릭하세요");

        for (int i = 0; i < original.getSize(); i++) {
            ShopItemData data = slotData.get(i);
            if (data != null) {
                settingsInv.setItem(i, buildSettingsDisplayItem(data));
            } else {
                settingsInv.setItem(i, emptySlotItem.clone());
            }
        }

        Session session = new Session(shopId, title);
        session.mainInventory = settingsInv;
        session.transitioning = true;
        sessions.put(player.getUniqueId(), session);

        player.openInventory(settingsInv);
        return true;
    }

    private ItemStack buildSettingsDisplayItem(ShopItemData data) {
        ItemStack base = plugin.getShopManager().getIcon(data);
        if (base == null) base = new ItemStack(Material.BARRIER);
        ItemStack item = base.clone();
        item.setAmount(1);

        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            List<String> lore = new ArrayList<>();
            lore.add("§8§m--------------------------------");
            lore.add("§7등록이름: §f" + data.getItemName());
            lore.add("§a구매가: §f" + (data.getBuyPrice() <= 0 ? "미설정" : data.getBuyPrice() + "원"));
            lore.add("§a구매재고: §f" + (data.isInfiniteStock() ? "무한" : data.getStock() + "개"));
            lore.add("§c판매가: §f" + (data.getSellPrice() <= 0 ? "미설정" : data.getSellPrice() + "원"));
            lore.add("§c판매한도: §f" + (data.isInfiniteSalesLimit() ? "무한" : data.getSalesLimit() + "개"));
            lore.add("§b연동: §f" + (data.getLinkedItemName() == null ? "없음" : data.getLinkedItemName() + " x" + data.getLinkedAmount()));
            lore.add("§d매입한도풀: §f" + (data.getPoolId() == null ? "없음" : data.getPoolId() + " (단위 " + data.getPoolUnitsPerItem() + ")"));
            lore.add("§8§m--------------------------------");
            lore.add("§e▶ 클릭하여 구매/판매/연동 설정 변경");
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    public void handleMainClick(Player player, int slot, ItemStack cursor) {
        Session session = sessions.get(player.getUniqueId());
        if (session == null) return;

        ShopManager shopManager = plugin.getShopManager();
        ShopItemData data = shopManager.getSlotDataMap(session.shopId).get(slot);

        if (data != null) {
            openDetailUI(player, session, slot, data);
        } else {
            if (cursor == null || cursor.getType() == Material.AIR) {
                player.sendMessage("§c아래 인벤토리에서 상점에 등록할 아이템을 마우스로 집은 상태로 빈 칸(하얀 유리)을 클릭하세요!");
                return;
            }

            session.registeringItem = cursor.clone();
            session.registeringItem.setAmount(1);
            session.registeringSlot = slot;
            session.pendingInput = InputType.REGISTER_ITEM;

            // 💡 [버그 수정 1] 클릭 도중 창을 닫을 때는 1틱 딜레이를 줌 (고스트 아이템 방지)
            Bukkit.getScheduler().runTask(plugin, player::closeInventory);
            
            player.sendMessage("§8=================================");
            player.sendMessage("§e[상품 등록] §f해당 아이템을 " + slot + "번 슬롯에 등록합니다.");
            player.sendMessage("§a채팅으로 아래 형식에 맞춰 입력해주세요. §7(종료: '취소')");
            player.sendMessage("§b형식: §f[상품이름] [구매가격] [판매가격] [구매재고] [판매한도]");
            player.sendMessage("§7예시: 다이아몬드 5000 1000 무한 무한");
            player.sendMessage("§8=================================");
        }
    }

    private void openDetailUI(Player player, Session session, int slot, ShopItemData data) {
        Inventory detail = Bukkit.createInventory(null, DETAIL_SIZE, "§4[설정] §f" + data.getItemName());

        ItemStack glass = paneItem(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < DETAIL_SIZE; i++) detail.setItem(i, glass);

        ItemStack preview = plugin.getShopManager().getIcon(data);
        if (preview == null) preview = new ItemStack(Material.BARRIER);
        preview = preview.clone();
        preview.setAmount(1);
        ItemMeta previewMeta = preview.getItemMeta();
        if (previewMeta != null) {
            previewMeta.setLore(Collections.singletonList("§7현재 설정 중인 상품입니다."));
            preview.setItemMeta(previewMeta);
        }
        detail.setItem(SLOT_PREVIEW, preview);

        detail.setItem(SLOT_BUY, buildOptionItem(Material.LIME_STAINED_GLASS_PANE, "§a§l[ 구매 설정 ]",
                "§f좌클릭: §a구매 재고(수량) 설정",
                "§f우클릭: §a구매 가격 설정",
                "§7현재 가격: §f" + (data.getBuyPrice() <= 0 ? "미설정" : data.getBuyPrice() + "원"),
                "§7현재 재고: §f" + (data.isInfiniteStock() ? "무한" : data.getStock() + "개")));

        detail.setItem(SLOT_SELL, buildOptionItem(Material.RED_STAINED_GLASS_PANE, "§c§l[ 판매 설정 ]",
                "§f좌클릭: §c판매 한도(수량) 설정",
                "§f우클릭: §c판매 가격 설정",
                "§7현재 가격: §f" + (data.getSellPrice() <= 0 ? "미설정" : data.getSellPrice() + "원"),
                "§7현재 한도: §f" + (data.isInfiniteSalesLimit() ? "무한" : data.getSalesLimit() + "개")));

        detail.setItem(SLOT_LINK, buildOptionItem(Material.IRON_CHAIN, "§b§l[ 연동 설정 ]",
                "§f클릭: §b연동 상품/수량 설정",
                "§7현재 연동: §f" + (data.getLinkedItemName() == null ? "없음" : data.getLinkedItemName() + " x" + data.getLinkedAmount()),
                "§7(같은 상점 내 다른 상품과 재고/매입한도가 함께 소모됩니다)"));

        detail.setItem(SLOT_POOL, buildOptionItem(Material.HOPPER, "§d§l[ 매입한도 풀 연결 ]",
                "§f클릭: §d매입한도 풀 이름/소모단위 설정",
                "§7현재 연결: §f" + (data.getPoolId() == null ? "없음" : data.getPoolId() + " (단위 " + data.getPoolUnitsPerItem() + ")"),
                "§7(여러 상품이 같은 매입 가능 총량을 나눠 쓰게 함, 예: 다이아몬드/블럭)",
                "§7(구매재고는 이 풀과 무관하게 독립적으로 관리됩니다)",
                "§7(풀 총량 자체는 §f/상점 재고풀설정§7 명령어로 관리)"));

        detail.setItem(SLOT_DELETE, buildOptionItem(Material.BARRIER, "§4§l[ 상품 삭제 ]",
                "§f클릭: §c이 상품을 상점에서 완전히 삭제",
                "§c⚠ 되돌릴 수 없습니다!",
                "§7(채팅창에 '삭제'라고 정확히 입력해야 확정됩니다)"));

        detail.setItem(SLOT_BACK, buildOptionItem(Material.ARROW, "§e◀ 목록으로 돌아가기"));

        session.detailInventory = detail;
        session.editingSlot = slot;
        session.editingItemName = data.getItemName();
        session.transitioning = true;

        // 💡 [버그 수정 2] 클릭 도중 창을 열 때는 1틱 딜레이를 줌
        Bukkit.getScheduler().runTask(plugin, () -> player.openInventory(detail));
    }

    private ItemStack paneItem(Material mat, String name) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            meta.setHideTooltip(true);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack buildOptionItem(Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            if (lore.length > 0) meta.setLore(Arrays.asList(lore));
            item.setItemMeta(meta);
        }
        return item;
    }

    public void handleDetailClick(Player player, int slot, boolean isRightClick) {
        Session session = sessions.get(player.getUniqueId());
        if (session == null || session.editingSlot == null) return;

        if (slot == SLOT_BACK) {
            openMainSettingsUI(player, session.shopId);
            return;
        }

        InputType type;
        if (slot == SLOT_BUY) {
            type = isRightClick ? InputType.BUY_PRICE : InputType.BUY_STOCK;
        } else if (slot == SLOT_SELL) {
            type = isRightClick ? InputType.SELL_PRICE : InputType.SELL_LIMIT;
        } else if (slot == SLOT_LINK) {
            type = InputType.LINK_SET;
        } else if (slot == SLOT_POOL) {
            type = InputType.POOL_SET;
        } else if (slot == SLOT_DELETE) {
            type = InputType.ITEM_DELETE;
        } else {
            return;
        }

        session.pendingInput = type;
        
        // 💡 [버그 수정 3] 클릭 도중 창을 닫을 때는 1틱 딜레이를 줌
        Bukkit.getScheduler().runTask(plugin, player::closeInventory);

        String guide = switch (type) {
            case BUY_PRICE -> "§a구매 가격§f을 채팅으로 입력해주세요. §7(취소: 취소)";
            case BUY_STOCK -> "§a구매 재고 수량§f을 채팅으로 입력해주세요. §7(무한: '무한' 또는 '9999' / 취소: 취소)";
            case SELL_PRICE -> "§c판매 가격§f을 채팅으로 입력해주세요. §7(취소: 취소)";
            case SELL_LIMIT -> "§c판매 한도 수량§f을 채팅으로 입력해주세요. §7(무한: '무한' 또는 '9999' / 취소: 취소)";
            case LINK_SET -> "§b연동할 상품이름과 수량§f을 \"이름 수량\" 형식으로 입력해주세요. §7(예: 다이아몬드 2 / 해제: '해제' / 취소: '취소')";
            case POOL_SET -> "§d연결할 매입한도 풀 이름과 소모단위§f를 \"풀이름 단위\" 형식으로 입력해주세요. §7(예: 다이아몬드원석 9 / 해제: '해제' / 취소: '취소')";
            case ITEM_DELETE -> "§4정말 이 상품을 삭제하시겠습니까? §f채팅창에 §c'삭제'§f라고 정확히 입력하면 확정됩니다. §7(취소: '취소')";
            default -> "";
        };

        player.sendMessage("§8§m--------------------------------");
        player.sendMessage("§6⚙ [상점설정] §f" + guide);
        player.sendMessage("§8§m--------------------------------");
    }

    private long parseQuantity(String input) {
        String trimmed = input.trim();
        if (trimmed.equalsIgnoreCase("무한") || trimmed.equalsIgnoreCase("infinite") || trimmed.equals("9999")) {
            return ShopItemData.INFINITE;
        }
        return Long.parseLong(trimmed);
    }

    public void handleChatInput(Player player, String message) {
        Session session = sessions.get(player.getUniqueId());
        if (session == null || session.pendingInput == null) return;

        if (message.equalsIgnoreCase("취소")) {
            session.pendingInput = null;
            session.registeringItem = null;
            session.registeringSlot = null;
            player.sendMessage("§c[상점설정] 입력이 취소되었습니다.");
            openMainSettingsUI(player, session.shopId);
            return;
        }

        InputType type = session.pendingInput;
        ShopManager shopManager = plugin.getShopManager();

        if (type == InputType.REGISTER_ITEM) {
            String[] args = message.split("\\s+");
            if (args.length != 5) {
                player.sendMessage("§c입력 형식이 잘못되었습니다! 다시 입력해주세요. (예: 다이아몬드 5000 1000 무한 무한)");
                return;
            }

            try {
                String itemName = args[0];
                long buyPrice = Long.parseLong(args[1]);
                long sellPrice = Long.parseLong(args[2]);
                long buyStock = parseQuantity(args[3]);
                long sellLimit = parseQuantity(args[4]);

                String refusal = shopManager.getRefusal(session.registeringItem);
                if (buyPrice > 0 && refusal != null) {
                    player.sendMessage("§c" + refusal + " §7유저에게서 사들이기만 하려면 구매가격을 0으로 적어주세요. (취소: '취소')");
                    return;
                }

                String base64 = Base64Util.itemStackToBase64(session.registeringItem);

                boolean success = shopManager.registerItem(session.shopId, itemName, session.registeringSlot, base64);
                if (success) {
                    shopManager.setBuyConfig(session.shopId, itemName, buyPrice, buyStock);
                    shopManager.setSellConfig(session.shopId, itemName, sellPrice, sellLimit);

                    player.sendMessage("§8§m--------------------------------");
                    player.sendMessage("§6⚙ [상점설정] §a성공적으로 [" + itemName + "] 상품이 등록되었습니다!");
                    player.sendMessage("§8§m--------------------------------");
                } else {
                    player.sendMessage("§c상품 등록에 실패했습니다. (이미 존재하는 이름이거나 잘못된 슬롯)");
                }

                session.pendingInput = null;
                session.registeringItem = null;
                session.registeringSlot = null;
                openMainSettingsUI(player, session.shopId);

            } catch (NumberFormatException e) {
                player.sendMessage("§c가격에는 숫자를, 수량에는 숫자 또는 '무한'을 입력해주세요! 다시 입력해주세요.");
            }
            return;
        }

        if (type == InputType.LINK_SET) {
            if (message.equalsIgnoreCase("해제")) {
                boolean success = shopManager.setLinkConfig(session.shopId, session.editingItemName, null, 0);
                session.pendingInput = null;

                if (success) {
                    player.sendMessage("§8§m--------------------------------");
                    player.sendMessage("§6⚙ [상점설정] §a연동이 해제되었습니다.");
                    player.sendMessage("§8§m--------------------------------");
                } else {
                    player.sendMessage("§c연동 해제에 실패했습니다.");
                }
                openMainSettingsUI(player, session.shopId);
                return;
            }

            String[] args = message.split("\\s+");
            if (args.length != 2) {
                player.sendMessage("§c입력 형식이 잘못되었습니다! \"상품이름 수량\" 형식으로 입력해주세요. (예: 다이아몬드 2)");
                return;
            }

            try {
                String linkedItemName = args[0];
                long linkedAmount = Long.parseLong(args[1]);

                if (linkedAmount <= 0) {
                    player.sendMessage("§c연동수량은 1 이상이어야 합니다.");
                    return;
                }

                boolean success = shopManager.setLinkConfig(session.shopId, session.editingItemName, linkedItemName, linkedAmount);
                session.pendingInput = null;

                if (success) {
                    player.sendMessage("§8§m--------------------------------");
                    player.sendMessage("§6⚙ [상점설정] §a[" + session.editingItemName + "] §f상품이 §b[" + linkedItemName + "] §f상품과 연동되었습니다! (1개당 " + linkedAmount + "개 연동 소모)");
                    player.sendMessage("§8§m--------------------------------");
                } else {
                    player.sendMessage("§c연동 설정에 실패했습니다. (같은 상점에 존재하지 않는 상품이거나, 자기 자신을 연동 대상으로 지정했습니다)");
                }
                openMainSettingsUI(player, session.shopId);

            } catch (NumberFormatException e) {
                player.sendMessage("§c수량에는 숫자를 입력해주세요! 다시 입력해주세요.");
            }
            return;
        }

        if (type == InputType.POOL_SET) {
            if (message.equalsIgnoreCase("해제")) {
                boolean success = shopManager.setPoolConfig(session.shopId, session.editingItemName, null, 1);
                session.pendingInput = null;

                if (success) {
                    player.sendMessage("§8§m--------------------------------");
                    player.sendMessage("§6⚙ [상점설정] §a매입한도 풀 연결이 해제되었습니다.");
                    player.sendMessage("§7(매입한도가 독립 관리로 돌아갑니다. 필요하면 판매설정으로 다시 지정해주세요.)");
                    player.sendMessage("§8§m--------------------------------");
                } else {
                    player.sendMessage("§c매입한도 풀 해제에 실패했습니다.");
                }
                openMainSettingsUI(player, session.shopId);
                return;
            }

            String[] args = message.split("\\s+");
            if (args.length != 2) {
                player.sendMessage("§c입력 형식이 잘못되었습니다! \"풀이름 단위\" 형식으로 입력해주세요. (예: 다이아몬드원석 9)");
                return;
            }

            try {
                String poolId = args[0];
                long unitsPerItem = Long.parseLong(args[1]);

                if (unitsPerItem <= 0) {
                    player.sendMessage("§c소모단위는 1 이상이어야 합니다.");
                    return;
                }

                boolean success = shopManager.setPoolConfig(session.shopId, session.editingItemName, poolId, unitsPerItem);
                session.pendingInput = null;

                if (success) {
                    long poolAmount = shopManager.getPoolAmount(session.shopId, poolId);
                    player.sendMessage("§8§m--------------------------------");
                    player.sendMessage("§6⚙ [상점설정] §a[" + session.editingItemName + "] §f상품이 매입한도 풀 [§d" + poolId + "§f]에 연결되었습니다! (1개당 " + unitsPerItem + "단위 소모, 현재 풀 잔량 " + poolAmount + ")");
                    player.sendMessage("§7(풀 총량을 바꾸려면 §f/상점 재고풀설정§7 명령어를 사용하세요)");
                    player.sendMessage("§8§m--------------------------------");
                } else {
                    player.sendMessage("§c매입한도 풀 연결에 실패했습니다.");
                }
                openMainSettingsUI(player, session.shopId);

            } catch (NumberFormatException e) {
                player.sendMessage("§c소모단위에는 숫자를 입력해주세요! 다시 입력해주세요.");
            }
            return;
        }

        if (type == InputType.ITEM_DELETE) {
            if (!message.equals("삭제")) {
                player.sendMessage("§c정확히 '삭제'라고 입력하지 않아 취소되었습니다.");
                session.pendingInput = null;
                openMainSettingsUI(player, session.shopId);
                return;
            }

            boolean success = shopManager.unregisterItem(session.shopId, session.editingItemName);
            session.pendingInput = null;

            if (success) {
                player.sendMessage("§8§m--------------------------------");
                player.sendMessage("§6⚙ [상점설정] §c[" + session.editingItemName + "] §f상품이 상점에서 삭제되었습니다.");
                player.sendMessage("§8§m--------------------------------");
            } else {
                player.sendMessage("§c상품 삭제에 실패했습니다.");
            }
            openMainSettingsUI(player, session.shopId);
            return;
        }

        long value;
        try {
            boolean isQuantity = (type == InputType.BUY_STOCK || type == InputType.SELL_LIMIT);
            value = isQuantity ? parseQuantity(message) : Long.parseLong(message.trim());
        } catch (NumberFormatException e) {
            boolean isQuantity = (type == InputType.BUY_STOCK || type == InputType.SELL_LIMIT);
            player.sendMessage("§c올바른 숫자" + (isQuantity ? "나 '무한'" : "") + "을 입력해주세요. §7(취소: 취소)");
            return;
        }

        if (value < 0) {
            player.sendMessage("§c0 이상의 값을 입력해주세요. §7(취소: 취소)");
            return;
        }

        ShopItemData currentData = shopManager.getItemData(session.shopId, session.editingSlot);
        if (currentData == null) {
            player.sendMessage("§c상품 정보를 찾을 수 없습니다. 설정을 종료합니다.");
            session.pendingInput = null;
            removeSession(player.getUniqueId());
            return;
        }

        String resultMessage;
        switch (type) {
            case BUY_PRICE -> {
                String refusal = shopManager.getRefusal(currentData);
                if (value > 0 && refusal != null) {
                    resultMessage = "§c" + refusal;
                } else {
                    shopManager.setBuyConfig(session.shopId, session.editingItemName, value, currentData.getStock());
                    resultMessage = "§a구매 가격§f이 §e" + value + "원§f(으)로 설정되었습니다.";
                }
            }
            case BUY_STOCK -> {
                shopManager.setBuyConfig(session.shopId, session.editingItemName, currentData.getBuyPrice(), value);
                resultMessage = "§a구매 재고§f가 §e" + (value >= ShopItemData.INFINITE ? "무한" : value + "개") + "§f(으)로 설정되었습니다.";
            }
            case SELL_PRICE -> {
                shopManager.setSellConfig(session.shopId, session.editingItemName, value, currentData.getSalesLimit());
                resultMessage = "§c판매 가격§f이 §e" + value + "원§f(으)로 설정되었습니다.";
            }
            case SELL_LIMIT -> {
                if (currentData.hasPool()) {
                    resultMessage = "§c이 상품은 매입한도 풀(" + currentData.getPoolId() + ")에 연결되어 있어 한도를 개별 설정할 수 없습니다. §7(/상점 재고풀설정 명령어를 사용하세요)";
                } else {
                    shopManager.setSellConfig(session.shopId, session.editingItemName, currentData.getSellPrice(), value);
                    resultMessage = "§c판매 한도§f가 §e" + (value >= ShopItemData.INFINITE ? "무한" : value + "개") + "§f(으)로 설정되었습니다.";
                }
            }
            default -> resultMessage = "";
        }

        session.pendingInput = null;

        player.sendMessage("§8§m--------------------------------");
        player.sendMessage("§6⚙ [상점설정] " + resultMessage);
        player.sendMessage("§8§m--------------------------------");

        openMainSettingsUI(player, session.shopId);
    }
}