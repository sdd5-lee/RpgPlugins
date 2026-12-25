package org.Economy.utilityCore.manager;

import org.Economy.utilityCore.ItemGiver;
import org.Economy.utilityCore.UtilityCore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

public class RandomBoxSpinManager {

    public static final String TITLE_PREFIX = "§0[뽑기] ";
    private static final String ORIGIN = "랜덤상자";
    private static final int SIZE = 27;
    private static final int CENTER_SLOT = 13;
    private static final int TOTAL_STEPS = 40;

    private static final int[] RING = {
            0,1,2,3,4,5,6,7,8,
            17,26,25,24,23,22,21,20,19,18,
            9
    };

    private final UtilityCore plugin;
    private final RandomBoxManager boxManager;
    private final Map<UUID, SpinSession> sessions = new HashMap<>();

    public RandomBoxSpinManager(UtilityCore plugin, RandomBoxManager boxManager) {
        this.plugin = plugin;
        this.boxManager = boxManager;
    }

    private static class SpinSession {
        String boxName;
        Inventory inventory;
        ItemStack reward;
        boolean finished = false;
        int lastLit = -1;
        BukkitTask currentTask;
    }

    public boolean isSpinning(UUID uuid) {
        return sessions.containsKey(uuid);
    }

    public void openSpin(Player player, String boxName) {
        if (isSpinning(player.getUniqueId())) {
            player.sendMessage("§c[!] 이미 뽑기를 진행 중입니다.");
            return;
        }

        ItemStack reward = boxManager.draw(boxName);
        if (reward == null) {
            player.sendMessage("§c[!] 이 랜덤상자는 비어있습니다. 관리자에게 문의하세요.");
            return;
        }

        Inventory inv = Bukkit.createInventory(null, SIZE, TITLE_PREFIX + boxName);
        SpinSession session = new SpinSession();
        session.boxName = boxName;
        session.inventory = inv;
        session.reward = reward;
        sessions.put(player.getUniqueId(), session);

        ItemStack border = deco(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int slot : RING) inv.setItem(slot, border);
        fillDecorSlots(inv);
        inv.setItem(CENTER_SLOT, deco(Material.ENDER_EYE, "§e뽑는 중..."));

        player.openInventory(inv);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.8f);

        spinStep(player.getUniqueId(), 0);
    }

    private void spinStep(UUID uuid, int step) {
        SpinSession session = sessions.get(uuid);
        if (session == null) return;

        Inventory inv = session.inventory;

        int ringIndex = step % RING.length;
        int litSlot = RING[ringIndex];

        if (session.lastLit != -1) {
            inv.setItem(session.lastLit, deco(Material.GRAY_STAINED_GLASS_PANE, " "));
        }
        // 돌아가는 동안 보이는 것도 진짜 확률대로 나온다. 그사이 상자가 지워졌으면 받을 것만 보인다
        ItemStack glimpse = boxManager.draw(session.boxName);
        inv.setItem(litSlot, glimpse == null ? session.reward.clone() : glimpse);
        session.lastLit = litSlot;

        if (step >= TOTAL_STEPS) {
            finishSpin(uuid);
            return;
        }

        int delay = step < 22 ? 1 : Math.min(1 + (step - 22) / 3, 6);

        session.currentTask = Bukkit.getScheduler().runTaskLater(plugin,
                () -> spinStep(uuid, step + 1), delay);
    }

    private void finishSpin(UUID uuid) {
        SpinSession session = sessions.get(uuid);
        if (session == null) return;

        Inventory inv = session.inventory;
        for (int slot : RING) inv.setItem(slot, deco(Material.YELLOW_STAINED_GLASS_PANE, " "));

        ItemStack rewardDisplay = session.reward.clone();
        ItemMeta meta = rewardDisplay.getItemMeta();
        if (meta != null) {
            List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            lore.add("");
            lore.add("§e▶ 클릭하여 획득하세요!");
            meta.setLore(lore);
            rewardDisplay.setItemMeta(meta);
        }
        inv.setItem(CENTER_SLOT, rewardDisplay);

        session.finished = true;

        Player player = Bukkit.getPlayer(uuid);
        if (player != null) {
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        }
    }

    private void fillDecorSlots(Inventory inv) {
        ItemStack fill = deco(Material.BLACK_STAINED_GLASS_PANE, " ");
        for (int slot : new int[]{10, 11, 12, 14, 15, 16}) {
            inv.setItem(slot, fill);
        }
    }

    private ItemStack deco(Material mat, String name) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isSpinInventory(Inventory inv) {
        return inv.getSize() == SIZE && sessions.values().stream().anyMatch(s -> s.inventory.equals(inv));
    }

    public void handleClick(Player player, int rawSlot, Inventory clickedInv) {
        SpinSession session = sessions.get(player.getUniqueId());
        if (session == null || !session.inventory.equals(clickedInv)) return;

        if (rawSlot != CENTER_SLOT || !session.finished) return;

        ItemStack reward = session.reward;
        if (ItemGiver.give(player, reward, ORIGIN)) {
            player.sendMessage("§c[!] 인벤토리가 가득 차서 보상이 바닥에 떨어졌습니다!");
        } else {
            String name = reward.hasItemMeta() && reward.getItemMeta().hasDisplayName()
                    ? reward.getItemMeta().getDisplayName() : reward.getType().name();
            player.sendMessage("§6[🎁] §f뽑기에서 " + name + "§f을(를) 획득했습니다!");
        }
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.5f);

        sessions.remove(player.getUniqueId());
        player.closeInventory();
    }

    public void handleClose(Player player, Inventory closedInv) {
        SpinSession session = sessions.get(player.getUniqueId());
        if (session == null || !session.inventory.equals(closedInv)) return;

        if (session.currentTask != null) session.currentTask.cancel();

        // 보상은 뽑기를 시작할 때 이미 정해졌으므로, 도중에 닫거나 나가도 그대로 지급한다.
        sessions.remove(player.getUniqueId());
        ItemGiver.give(player, session.reward, ORIGIN);
        player.sendMessage("§7[뽑기] 확인하지 않고 창을 닫아 보상이 자동으로 지급되었습니다.");
    }

    // 플러그인이 꺼지는 중에는 InventoryCloseEvent를 받지 못하므로 진행 중인 뽑기를 직접 정산한다.
    public void shutdown() {
        Map<UUID, SpinSession> remaining = new HashMap<>(sessions);
        sessions.clear();
        for (Map.Entry<UUID, SpinSession> entry : remaining.entrySet()) {
            SpinSession session = entry.getValue();
            if (session.currentTask != null) session.currentTask.cancel();

            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) continue;
            ItemGiver.give(player, session.reward, ORIGIN);
            player.closeInventory();
        }
    }
}