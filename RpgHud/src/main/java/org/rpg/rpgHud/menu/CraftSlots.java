package org.rpg.rpgHud.menu;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgHud.HudSettings;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

/**
 * 인벤토리의 제작 칸을 편의 메뉴로 가는 버튼으로 쓴다. 제작 칸에는 아이템을 넣을 수 없다.
 * 유저가 인벤토리를 여는 것은 서버가 알 수 없고 칸을 누른 것만 알 수 있으므로, 칸을 누르면 창을 바꿔 연다.
 */
public final class CraftSlots implements Listener, Runnable {

    /** 버튼의 설명을 다시 보내는 간격. 접속, 부활, 월드 이동 때 클라이언트의 칸이 비워진다. */
    public static final int PERIOD = 20;
    /** 결과 칸과 제작 칸 네 개. */
    private static final int SLOTS = 5;

    private final Plugin plugin;
    private final RpgCoreApi core;
    private final Predicate<Player> pack;
    private final SlotPainter painter;
    private HudSettings settings;

    /** @param pack 리소스팩을 받은 유저인지 */
    public CraftSlots(Plugin plugin, RpgCoreApi core, Predicate<Player> pack, HudSettings settings) {
        this.plugin = plugin;
        this.core = core;
        this.pack = pack;
        this.painter = new SlotPainter(plugin.getLogger());
        this.settings = settings;
    }

    public void configure(HudSettings next) {
        if (settings.inventoryMenu() && !next.inventoryMenu()) clear();
        settings = next;
    }

    public void open(Player player) {
        new HudMenu(plugin, settings.shortcuts(), pack.test(player)).open(player);
    }

    private boolean isButton(InventoryView view, int rawSlot) {
        return settings.inventoryMenu() && view.getType() == InventoryType.CRAFTING && rawSlot >= 0 && rawSlot < SLOTS;
    }

    // ==========================================
    // 누르기
    // ==========================================

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(InventoryClickEvent event) {
        if (!isButton(event.getView(), event.getRawSlot()) || !(event.getWhoClicked() instanceof Player player)) return;
        event.setCancelled(true);
        boolean press = event.isLeftClick() || event.isRightClick();
        boolean empty = event.getCursor() == null || event.getCursor().getType().isAir();
        // 클릭 이벤트 안에서 창을 열면 안 되므로 다음 틱에 연다
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline() || player.isDead()) return;
            // 아이템을 든 채로 창을 바꾸면 인벤토리가 가득 찼을 때 바닥에 떨어진다
            if (press && empty && player.getOpenInventory().getType() == InventoryType.CRAFTING) open(player);
            else paint(player);
        });
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (event.getRawSlots().stream().anyMatch(slot -> isButton(event.getView(), slot))) event.setCancelled(true);
    }

    /** 레시피 책은 클릭 없이 제작 칸에 재료를 넣는다. 만들지 못하게 하고 바로 돌려준다. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepare(PrepareItemCraftEvent event) {
        if (!isButton(event.getView(), 1) || !(event.getView().getPlayer() instanceof Player player)) return;
        CraftingInventory grid = event.getInventory();
        grid.setResult(null);
        if (isEmpty(grid)) return;
        Bukkit.getScheduler().runTask(plugin, () -> giveBack(player, grid));
    }

    private static boolean isEmpty(CraftingInventory grid) {
        for (ItemStack item : grid.getMatrix()) if (item != null && !item.getType().isAir()) return false;
        return true;
    }

    private void giveBack(Player player, CraftingInventory grid) {
        // 그사이에 인벤토리를 닫았거나 나갔으면 바닐라가 이미 돌려주고 칸을 비웠다
        ItemStack[] matrix = grid.getMatrix();
        List<ItemStack> items = Arrays.stream(matrix).filter(item -> item != null && !item.getType().isAir()).map(ItemStack::clone).toList();
        if (items.isEmpty()) return;
        // 칸에 하나라도 남기면 onPrepare가 끝없이 다시 불려 서버가 멈춘다
        grid.setMatrix(new ItemStack[matrix.length]);
        core.giveItems(player, items, "제작 칸의 재료");
        player.updateInventory();
        paint(player);
    }

    // ==========================================
    // 버튼의 설명
    // ==========================================

    @Override
    public void run() {
        if (settings.inventoryMenu()) Bukkit.getOnlinePlayers().forEach(this::paint);
    }

    /** 모두 빈 칸으로 되돌린다. */
    public void clear() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            for (int slot = 0; slot < SLOTS; slot++) painter.send(player, slot, null);
        }
    }

    private void paint(Player player) {
        // 크리에이티브의 클라이언트는 자기 화면의 아이템을 서버에 만들어 달라고 하므로, 가짜 아이템이 진짜가 된다
        boolean shown = settings.inventoryMenu() && player.getGameMode() != GameMode.CREATIVE;
        boolean picture = pack.test(player);
        ItemStack button = shown ? button(picture) : null;
        // 버튼 그림은 제작 칸 네 개를 덮는다. 그림이 없으면 별 하나만 보여 준다. 나머지 칸을 눌러도 열린다
        for (int slot = 0; slot < SLOTS; slot++) painter.send(player, slot, slot == 1 || picture && slot > 1 ? button : null);
    }

    private static ItemStack button(boolean picture) {
        ItemStack item = Menu.button(Material.NETHER_STAR, "§e§l편의 메뉴", List.of("§7스탯, 스킬, 퀘스트, 파티처럼", "§7자주 쓰는 기능을 모아 둔 곳입니다.", "", "§e클릭: 열기 §8(/메뉴)"));
        if (!picture) return item;
        ItemMeta meta = item.getItemMeta();
        meta.setItemModel(new NamespacedKey("rpghud", "empty")); // 인벤토리 그림에 버튼이 그려져 있다
        item.setItemMeta(meta);
        return item;
    }
}
