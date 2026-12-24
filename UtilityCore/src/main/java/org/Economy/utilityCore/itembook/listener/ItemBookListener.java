package org.Economy.utilityCore.itembook.listener;

import org.Economy.utilityCore.Base64Util;
import org.Economy.utilityCore.UtilityCore;
import org.Economy.utilityCore.itembook.manager.ItemBookManager;
import org.Economy.utilityCore.itembook.manager.ItemBookSettingsManager;
import org.Economy.utilityCore.itembook.manager.RewardTableManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

public class ItemBookListener implements Listener {
    private final UtilityCore plugin;
    private final ItemBookManager bm;
    private final ItemBookSettingsManager sm;
    private final RewardTableManager tm;

    public ItemBookListener(UtilityCore plugin, ItemBookManager bm, ItemBookSettingsManager sm, RewardTableManager tm) {
        this.plugin = plugin;
        this.bm = bm;
        this.sm = sm;
        this.tm = tm;
    }

    @EventHandler
    public void onUseBookItem(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = e.getItem();
        if (item == null || item.getType() != Material.ENCHANTED_BOOK || !item.hasItemMeta()) return;

        String book = item.getItemMeta().getPersistentDataContainer()
                .get(bm.getBookItemKey(), PersistentDataType.STRING);
        if (book == null) return;

        e.setCancelled(true);
        Player player = e.getPlayer();
        if (!bm.getBookList().contains(book)) {
            player.sendMessage("§c도감이 존재하지 않습니다.");
            return;
        }
        player.openInventory(bm.createUserGUI(player, book, 1));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        String title = e.getView().getTitle();
        if (title.contains("도감") || title.contains("[세부설정]") || title.contains("[테이블 선택]") || title.contains("달성보상")) {
            for (int slot : e.getRawSlots()) {
                if (slot < e.getView().getTopInventory().getSize()) {
                    e.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player player)) return;
        String title = e.getView().getTitle();
        Inventory top = e.getView().getTopInventory();
        int slot = e.getRawSlot();

        // 1. 유저 도감 오픈 모드
        if (title.contains("도감 -") && !title.startsWith("§4")) {
            if (slot < top.getSize()) e.setCancelled(true); // 위쪽 GUI 잠금
            else if (e.isShiftClick()) e.setCancelled(true); // 쉬프트 클릭 방지

            if (slot >= top.getSize()) return; // 자기 가방 클릭은 통과

            String book = title.substring(2).split(" ")[0];
            int page = parsePage(title);

            // 이전/다음 페이지 버튼
            if (slot == 45) {
                if (page > 1) player.openInventory(bm.createUserGUI(player, book, page - 1));
                return;
            }
            if (slot == 53) {
                if (page < bm.getTotalPages(book)) player.openInventory(bm.createUserGUI(player, book, page + 1));
                return;
            }

            // 보상 상자 클릭
            if (slot == 4 || slot == 6 || slot == 8) {
                int req = slot == 4 ? 50 : (slot == 6 ? 75 : 100);
                if (bm.hasClaimed(player.getUniqueId(), book, req)) {
                    player.sendMessage("§c이미 수령한 보상입니다.");
                    return;
                }
                int total = bm.getTotalItems(book);
                int reg = bm.getRegCount(player.getUniqueId(), book);
                if (total > 0 && ((double) reg / total) * 100.0 >= req) {
                    bm.claimMilestone(player, book, req);
                    player.sendMessage("§a" + req + "% 보상을 수령했습니다!");
                    player.openInventory(bm.createUserGUI(player, book, page));
                } else {
                    player.sendMessage("§c달성도가 부족합니다.");
                }
                return;
            }

            // 아이템 등록 클릭 (현재 페이지 기준 콘텐츠 슬롯)
            String itemId = bm.getItemIdForSlot(book, page, slot);
            if (itemId == null) return;
            if (bm.hasRegistered(player.getUniqueId(), book, itemId)) {
                player.sendMessage("§c이미 등록된 아이템입니다.");
                return;
            }
            if (bm.tryRegisterItem(player, book, itemId)) {
                player.sendMessage("§a도감에 아이템을 등록했습니다!");
                player.openInventory(bm.createUserGUI(player, book, page)); // 새로고침
            } else {
                player.sendMessage("§c인벤토리에 일치하는 아이템이 없습니다.");
            }
            return;
        }

        // 2. 관리자 설정 모드 라우팅
        ItemBookSettingsManager.Session session = sm.getSession(player.getUniqueId());
        if (session == null) return;

        if (slot >= top.getSize()) {
            if (e.isShiftClick()) e.setCancelled(true); // 고스트 아이템 방지
            return;
        }
        e.setCancelled(true); // 상단 클릭 무조건 방어

        // 메인 허브 분기
        if (title.startsWith("§4[도감설정]")) {
            if (slot == 11) sm.openItemSettings(player, session);
            else if (slot == 15) sm.openMilestoneSettings(player, session);
        }
        // 아이템 목록 설정 분기
        else if (title.startsWith("§4[아이템설정]")) {
            if (slot == 49) sm.openMainHub(player, session.bookName);
            else if (slot == 45) {
                if (session.settingsPage > 1) { session.settingsPage--; sm.openItemSettings(player, session); }
            }
            else if (slot == 53) {
                if (session.settingsPage < bm.getAdminTotalPages(session.bookName)) { session.settingsPage++; sm.openItemSettings(player, session); }
            }
            else {
                String itemId = bm.getItemIdForSlot(session.bookName, session.settingsPage, slot);
                if (itemId != null) {
                    sm.openItemDetail(player, session, itemId);
                } else if (isContentSlot(slot)) {
                    ItemStack cursor = e.getCursor();
                    if (cursor == null || cursor.getType().isAir()) {
                        player.sendMessage("§c아래 인벤토리에서 모드 아이템을 집어 빈칸을 클릭하세요.");
                        return;
                    }
                    String newId = bm.allocateItemId(session.bookName);
                    session.cursorItem = cursor.clone();
                    session.editingItemId = newId;
                    sm.requireChatInput(player, session, ItemBookSettingsManager.InputType.REGISTER_NAME,
                            "아이템의 도감 표시 이름을 입력해주세요. (취소: 취소)");
                }
            }
        }
        // 미니 디테일 설정 분기
        else if (title.startsWith("§4[세부설정]")) {
            if (slot == 26) sm.openItemSettings(player, session);
            else if (slot == 15) { // 삭제
                bm.getData().set("books." + session.bookName + ".items." + session.editingItemId, null);
                bm.save();
                player.sendMessage("§c삭제 완료!");
                sm.openItemSettings(player, session);
            }
            else if (slot == 11) sm.requireChatInput(player, session, ItemBookSettingsManager.InputType.EDIT_NAME, "새로운 이름을 입력하세요.");
            else if (slot == 20) sm.requireChatInput(player, session, ItemBookSettingsManager.InputType.ITEM_MONEY, "지급할 금액(숫자)을 입력하세요.");
            else if (slot == 24) sm.openTableSelector(player, session);
            else if (slot == 22) sm.requireChatInput(player, session, ItemBookSettingsManager.InputType.RESET_CONFIRM, "유저 기록을 초기화합니다. yes/no 입력");
        }
        // 달성 보상 목록 (50/75/100%)
        else if (title.startsWith("§4[달성보상]")) {
            if (slot == 22) sm.openMainHub(player, session.bookName);
            else if (slot == 11) sm.openMilestoneDetail(player, session, 50);
            else if (slot == 13) sm.openMilestoneDetail(player, session, 75);
            else if (slot == 15) sm.openMilestoneDetail(player, session, 100);
        }
        // 달성 보상 개별(하나의 %) 상세 설정
        else if (title.startsWith("§4[달성보상설정]")) {
            if (slot == 22) sm.openMilestoneSettings(player, session);
            else if (slot == 11) sm.requireChatInput(player, session, ItemBookSettingsManager.InputType.MILESTONE_MONEY, "지급할 금액(숫자)을 입력하세요.");
            else if (slot == 15) sm.openTableSelector(player, session);
        }
        // 테이블 선택기 (아이템 보상 / 마일스톤 보상 둘 다에서 진입)
        else if (title.startsWith("§0[테이블 선택]")) {
            ItemStack clicked = e.getCurrentItem();
            if (clicked != null && clicked.hasItemMeta()) {
                String tableName = clicked.getItemMeta().getDisplayName().substring(2); // "§a이름" 추출
                if (session.editingMilestone != null) {
                    bm.getData().set("books." + session.bookName + ".milestones." + session.editingMilestone + ".table", tableName);
                    bm.save();
                    player.sendMessage("§a테이블 [" + tableName + "] 연동 완료!");
                    sm.openMilestoneDetail(player, session, session.editingMilestone);
                } else {
                    bm.getData().set("books." + session.bookName + ".items." + session.editingItemId + ".table", tableName);
                    bm.save();
                    player.sendMessage("§a테이블 [" + tableName + "] 연동 완료!");
                    sm.openItemDetail(player, session, session.editingItemId);
                }
            }
        }
    }

    /** 아이템 설정창의 2~4줄 실제 아이템 자리(테두리 제외)인지 여부 */
    private boolean isContentSlot(int slot) {
        for (int s : ItemBookManager.CONTENT_SLOTS) if (s == slot) return true;
        return false;
    }

    /** "이름 도감 - N페이지" 형태의 제목에서 페이지 번호(N)를 파싱 (실패 시 1) */
    private int parsePage(String title) {
        try {
            String tail = title.substring(title.lastIndexOf(" - ") + 3); // "N페이지"
            String digits = tail.replace("페이지", "").trim();
            return Integer.parseInt(digits);
        } catch (Exception ex) {
            return 1;
        }
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent e) {
        Player player = e.getPlayer();
        ItemBookSettingsManager.Session session = sm.getSession(player.getUniqueId());
        if (session == null || session.pendingInput == null) return;

        e.setCancelled(true);
        String msg = e.getMessage().trim();

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (msg.equals("취소") || msg.equals("no")) {
                player.sendMessage("§c입력이 취소되었습니다.");
                ItemBookSettingsManager.InputType cancelledType = session.pendingInput;
                session.pendingInput = null;
                if (cancelledType == ItemBookSettingsManager.InputType.REGISTER_NAME) sm.openItemSettings(player, session);
                else if (cancelledType == ItemBookSettingsManager.InputType.MILESTONE_MONEY) sm.openMilestoneDetail(player, session, session.editingMilestone);
                else sm.openItemDetail(player, session, session.editingItemId);
                return;
            }

            String path = "books." + session.bookName + ".items." + session.editingItemId;

            switch (session.pendingInput) {
                case REGISTER_NAME -> {
                    bm.getData().set(path + ".b64", Base64Util.itemStackToBase64(session.cursorItem));
                    bm.getData().set(path + ".name", msg);
                    bm.save();
                    player.sendMessage("§a성공적으로 아이템을 등록했습니다!");
                    sm.openItemSettings(player, session);
                }
                case EDIT_NAME -> {
                    bm.getData().set(path + ".name", msg);
                    bm.save();
                    sm.openItemDetail(player, session, session.editingItemId);
                }
                case ITEM_MONEY -> {
                    try {
                        long amt = Long.parseLong(msg);
                        bm.getData().set(path + ".money", amt);
                        bm.save();
                        sm.openItemDetail(player, session, session.editingItemId);
                    } catch (Exception ex) { player.sendMessage("§c숫자만 입력해주세요."); }
                }
                case MILESTONE_MONEY -> {
                    try {
                        long amt = Long.parseLong(msg);
                        bm.getData().set("books." + session.bookName + ".milestones." + session.editingMilestone + ".money", amt);
                        bm.save();
                        sm.openMilestoneDetail(player, session, session.editingMilestone);
                    } catch (Exception ex) { player.sendMessage("§c숫자만 입력해주세요."); }
                }
                case RESET_CONFIRM -> {
                    if (msg.equalsIgnoreCase("yes")) {
                        // 전체 유저 순회하며 삭제
                        if (bm.getData().contains("players")) {
                            for (String uuid : bm.getData().getConfigurationSection("players").getKeys(false)) {
                                bm.getData().set("players." + uuid + "." + session.bookName + ".registered." + session.editingItemId, null);
                            }
                            bm.save();
                            player.sendMessage("§a모든 유저 기록 초기화 완료.");
                        }
                    }
                    sm.openItemDetail(player, session, session.editingItemId);
                }
            }
            session.pendingInput = null;
        });
    }

    @EventHandler public void onClose(InventoryCloseEvent e) {
        String title = e.getView().getTitle();

        // 보상테이블 편집기: 닫을 때 현재 인벤토리 내용을 그대로 저장
        String tablePrefix = "§0[보상테이블 수정] ";
        if (title.startsWith(tablePrefix)) {
            String tableName = title.substring(tablePrefix.length());
            tm.saveTable(tableName, e.getInventory().getContents());
            return;
        }

        ItemBookSettingsManager.Session s = sm.getSession(e.getPlayer().getUniqueId());
        if (s != null) {
            if (s.transitioning) s.transitioning = false;
            else if (s.pendingInput == null) sm.removeSession(e.getPlayer().getUniqueId());
        }
    }
    @EventHandler public void onQuit(PlayerQuitEvent e) { sm.removeSession(e.getPlayer().getUniqueId()); }
}