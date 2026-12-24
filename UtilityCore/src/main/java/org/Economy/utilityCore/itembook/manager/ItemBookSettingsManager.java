package org.Economy.utilityCore.itembook.manager;

import org.Economy.utilityCore.Base64Util;
import org.Economy.utilityCore.UtilityCore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ItemBookSettingsManager {
    private final UtilityCore plugin;
    private final ItemBookManager bookManager;
    private final RewardTableManager tableManager;

    public enum InputType { REGISTER_NAME, EDIT_NAME, ITEM_MONEY, MILESTONE_MONEY, RESET_CONFIRM }

    public static class Session {
        public String bookName;
        public Inventory currentGUI;
        public boolean transitioning;
        public InputType pendingInput;
        
        // 아이템 설정용 임시 데이터 (슬롯번호가 아니라 ID로 추적 - 삭제/재사용에도 기록이 안 꼬임)
        public String editingItemId;
        public ItemStack cursorItem;
        public int settingsPage = 1; // [아이템설정] 창의 현재 페이지
        
        // 마일스톤 설정용 (null이면 지금 아이템을 편집 중, 값이 있으면 그 달성도(%)를 편집 중)
        public Integer editingMilestone;
        
        public Session(String bookName) { this.bookName = bookName; }
    }

    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    public ItemBookSettingsManager(UtilityCore plugin, ItemBookManager bm, RewardTableManager tm) {
        this.plugin = plugin;
        this.bookManager = bm;
        this.tableManager = tm;
    }

    public Session getSession(UUID uuid) { return sessions.get(uuid); }
    public void removeSession(UUID uuid) { sessions.remove(uuid); }

    // --- GUI 1: 메인 허브 ---
    public void openMainHub(Player player, String book) {
        Inventory inv = Bukkit.createInventory(null, 27, "§4[도감설정] §f" + book);
        inv.setItem(11, buildItem(Material.WRITABLE_BOOK, "§e[ 도감 아이템 설정 ]", "§7클릭하여 아이템 목록을 관리합니다."));
        inv.setItem(15, buildItem(Material.DIAMOND, "§b[ 달성 보상 설정 ]", "§7클릭하여 구간별 보상을 설정합니다."));
        
        Session session = new Session(book);
        session.currentGUI = inv;
        session.transitioning = true;
        sessions.put(player.getUniqueId(), session);
        Bukkit.getScheduler().runTask(plugin, () -> player.openInventory(inv));
    }

    // --- GUI 2: 54칸 아이템 등록/목록 창 (페이지네이션 지원) ---
    public void openItemSettings(Player player, Session session) {
        int totalPages = bookManager.getAdminTotalPages(session.bookName);
        session.settingsPage = Math.max(1, Math.min(session.settingsPage, totalPages));

        Inventory inv = Bukkit.createInventory(null, 54,
                "§4[아이템설정] §f" + session.bookName + " §7(" + session.settingsPage + "/" + totalPages + ")");
        for(int i=0; i<9; i++) inv.setItem(i, bookManager.getFrameItem());

        for (int i = 9; i <= 35; i++) {
            if (i % 9 == 0 || i % 9 == 8) inv.setItem(i, bookManager.getFrameItem());
        }

        for (int i = 36; i <= 53; i++) inv.setItem(i, bookManager.getFrameItem());
        inv.setItem(49, buildItem(Material.ARROW, "§e◀ 메인 메뉴로 돌아가기"));
        if (session.settingsPage > 1) inv.setItem(45, buildItem(Material.RED_STAINED_GLASS_PANE, "§c◀ 이전 페이지"));
        if (session.settingsPage < totalPages) inv.setItem(53, buildItem(Material.RED_STAINED_GLASS_PANE, "§c다음 페이지 ▶"));

        List<String> ids = bookManager.getItemIds(session.bookName);
        int startIdx = (session.settingsPage - 1) * ItemBookManager.PAGE_SIZE;
        for (int offset = 0; offset < ItemBookManager.CONTENT_SLOTS.length; offset++) {
            int slot = ItemBookManager.CONTENT_SLOTS[offset];
            int idx = startIdx + offset;
            if (idx >= ids.size()) {
                inv.setItem(slot, buildItem(Material.GRAY_STAINED_GLASS_PANE, "§7[ 빈 칸 ]",
                        "§f인벤토리에서 등록할 아이템을", "§f마우스로 집어 이곳을 클릭하세요."));
                continue;
            }
            String id = ids.get(idx);
            String path = "books." + session.bookName + ".items." + id;
            ItemStack base = Base64Util.itemStackFromBase64(bookManager.getData().getString(path + ".b64"));
            String name = bookManager.getData().getString(path + ".name");
            ItemStack display = base.clone();
            ItemMeta meta = display.getItemMeta();
            meta.setDisplayName("§f" + name);
            meta.setLore(Arrays.asList("§e▶ 클릭하여 세부 설정"));
            display.setItemMeta(meta);
            inv.setItem(slot, display);
        }

        session.currentGUI = inv;
        session.transitioning = true;
        Bukkit.getScheduler().runTask(plugin, () -> player.openInventory(inv));
    }

    // --- GUI 3: 개별 아이템 미니 세부 설정 (27칸) ---
    public void openItemDetail(Player player, Session session, String itemId) {
        Inventory inv = Bukkit.createInventory(null, 27, "§4[세부설정] §f" + session.bookName);
        for(int i=0; i<27; i++) inv.setItem(i, buildItem(Material.BLACK_STAINED_GLASS_PANE, " "));
        
        String path = "books." + session.bookName + ".items." + itemId;
        ItemStack base = Base64Util.itemStackFromBase64(bookManager.getData().getString(path + ".b64"));
        
        inv.setItem(13, base); // 프리뷰
        inv.setItem(11, buildItem(Material.NAME_TAG, "§e📝 이름 수정"));
        inv.setItem(15, buildItem(Material.BARRIER, "§c🗑️ 아이템 삭제"));
        
        long money = bookManager.getData().getLong(path + ".money", 0);
        inv.setItem(20, buildItem(Material.GOLD_INGOT, "§6💰 개별 보상 [돈]", "§7현재: " + money + "원"));
        
        String table = bookManager.getData().getString(path + ".table", "없음");
        inv.setItem(24, buildItem(Material.CHEST, "§b🎁 개별 보상 [테이블]", "§7현재: " + table));
        
        inv.setItem(22, buildItem(Material.TNT, "§4💣 유저 전체 기록 초기화"));
        inv.setItem(26, buildItem(Material.ARROW, "§e◀ 뒤로 가기"));

        session.currentGUI = inv;
        session.editingItemId = itemId;
        session.editingMilestone = null; // 아이템 편집 모드로 전환
        session.transitioning = true;
        Bukkit.getScheduler().runTask(plugin, () -> player.openInventory(inv));
    }

    // --- GUI 4: 달성 보상(마일스톤) 목록 - 50/75/100% ---
    public void openMilestoneSettings(Player player, Session session) {
        Inventory inv = Bukkit.createInventory(null, 27, "§4[달성보상] §f" + session.bookName);
        for (int i = 0; i < 27; i++) inv.setItem(i, buildItem(Material.BLACK_STAINED_GLASS_PANE, " "));

        inv.setItem(11, milestoneIcon(session.bookName, 50, Material.EMERALD));
        inv.setItem(13, milestoneIcon(session.bookName, 75, Material.DIAMOND));
        inv.setItem(15, milestoneIcon(session.bookName, 100, Material.NETHER_STAR));
        inv.setItem(22, buildItem(Material.ARROW, "§e◀ 뒤로 가기"));

        session.currentGUI = inv;
        session.transitioning = true;
        Bukkit.getScheduler().runTask(plugin, () -> player.openInventory(inv));
    }

    private ItemStack milestoneIcon(String book, int threshold, Material material) {
        String path = "books." + book + ".milestones." + threshold;
        long money = bookManager.getData().getLong(path + ".money", 0);
        String table = bookManager.getData().getString(path + ".table", "없음");
        return buildItem(material, "§e완성도 " + threshold + "% 보상",
                "§7현재 금액: §f" + money + "원",
                "§7현재 테이블: §f" + table,
                "§b클릭하여 수정");
    }

    // --- GUI 5: 달성 보상 개별(50 또는 75 또는 100%) 상세 설정 ---
    public void openMilestoneDetail(Player player, Session session, int threshold) {
        Inventory inv = Bukkit.createInventory(null, 27, "§4[달성보상설정] §f" + session.bookName + " (" + threshold + "%)");
        for (int i = 0; i < 27; i++) inv.setItem(i, buildItem(Material.BLACK_STAINED_GLASS_PANE, " "));

        String path = "books." + session.bookName + ".milestones." + threshold;
        long money = bookManager.getData().getLong(path + ".money", 0);
        String table = bookManager.getData().getString(path + ".table", "없음");

        inv.setItem(11, buildItem(Material.GOLD_INGOT, "§6💰 보상 금액 수정", "§7현재: " + money + "원"));
        inv.setItem(15, buildItem(Material.CHEST, "§b🎁 보상 테이블 연동", "§7현재: " + table,
                "§7(생성된 보상테이블이 없으면 목록이 비어있습니다)"));
        inv.setItem(22, buildItem(Material.ARROW, "§e◀ 뒤로 가기"));

        session.currentGUI = inv;
        session.editingMilestone = threshold; // 마일스톤 편집 모드로 전환
        session.transitioning = true;
        Bukkit.getScheduler().runTask(plugin, () -> player.openInventory(inv));
    }

    // --- 테이블 선택기 (공용) ---
    public void openTableSelector(Player player, Session session) {
        Inventory inv = Bukkit.createInventory(null, 54, "§0[테이블 선택] §f" + session.bookName);
        List<String> tables = tableManager.getTableList();
        for (int i = 0; i < tables.size(); i++) {
            inv.setItem(i, buildItem(Material.CHEST, "§a" + tables.get(i), "§7클릭하여 연결합니다."));
        }
        session.currentGUI = inv;
        session.transitioning = true;
        Bukkit.getScheduler().runTask(plugin, () -> player.openInventory(inv));
    }

    public ItemStack buildItem(Material mat, String name, String... lore) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(name);
        if (lore.length > 0) meta.setLore(Arrays.asList(lore));
        item.setItemMeta(meta);
        return item;
    }

    public void requireChatInput(Player player, Session session, InputType type, String msg) {
        session.pendingInput = type;
        session.transitioning = true;
        Bukkit.getScheduler().runTask(plugin, player::closeInventory);
        player.sendMessage("§8=================================");
        player.sendMessage("§e" + msg);
        player.sendMessage("§8=================================");
    }
}