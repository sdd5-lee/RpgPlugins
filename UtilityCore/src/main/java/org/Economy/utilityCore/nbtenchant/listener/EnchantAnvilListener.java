package org.Economy.utilityCore.nbtenchant.listener;

import org.Economy.utilityCore.nbtenchant.manager.EnchantManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class EnchantAnvilListener implements Listener {
    private final EnchantManager manager;
    private final JavaPlugin plugin;

    public EnchantAnvilListener(EnchantManager manager, JavaPlugin plugin) {
        this.manager = manager;
        this.plugin = plugin;
    }

    // /인챈트 모루 명령어 실행 시 호출되는 GUI 오픈 메서드[cite: 8]
    public void openAnvil(Player player) {
        Inventory inv = Bukkit.createInventory(null, 27, "§0[커스텀 모루]");

        // 1. 기본 배경 흑유리판 설정
        ItemStack pane = new ItemStack(Material.BLACK_STAINED_GLASS_PANE);
        ItemMeta pMeta = pane.getItemMeta();
        if (pMeta != null) { pMeta.setDisplayName(" "); pane.setItemMeta(pMeta); }

        for (int i = 0; i < 27; i++) {
            inv.setItem(i, pane);
        }

        // 2. 장비 올려두는 곳 위치 안내 (가이드 책)
        ItemStack eqGuide = new ItemStack(Material.BOOK);
        ItemMeta eqMeta = eqGuide.getItemMeta();
        eqMeta.setDisplayName("§e[ 장비 장착 ]");
        eqMeta.setLore(List.of("§7아래 빈칸에 인챈트할 장비를 올려주세요."));
        eqGuide.setItemMeta(eqMeta);
        inv.setItem(2, eqGuide); // 슬롯 11의 바로 위

        // 3. 인챈트 책 올려두는 곳 위치 안내 (가이드 책)
        ItemStack bookGuide = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta bkMeta = bookGuide.getItemMeta();
        bkMeta.setDisplayName("§d[ 인챈트 책 장착 ]");
        bkMeta.setLore(List.of("§7아래 빈칸에 인챈트 책을 올려주세요."));
        bookGuide.setItemMeta(bkMeta);
        inv.setItem(4, bookGuide); // 슬롯 13의 바로 위

        // 4. 강화 버튼 (모루) 설정
        ItemStack anvilBtn = new ItemStack(Material.ANVIL);
        ItemMeta anvilMeta = anvilBtn.getItemMeta();
        anvilMeta.setDisplayName("§a[ 강화 하기 ]");
        anvilMeta.setLore(List.of(
                "§7장비와 책을 올린 후 이 버튼을 클릭하세요.",
                "",
                "§c주의: 강화된 아이템은 즉시 인벤토리로 들어옵니다!"
        ));
        anvilBtn.setItemMeta(anvilMeta);
        inv.setItem(15, anvilBtn);

        // 5. 실제 아이템을 넣을 슬롯(11, 13)은 깔끔하게 비워둠
        inv.setItem(11, null);
        inv.setItem(13, null);

        player.openInventory(inv);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTitle().equals("§0[커스텀 모루]")) {
            for (int slot : e.getRawSlots()) {
                // 11번(장비), 13번(책) 슬롯 외에는 드래그 금지[cite: 8]
                if (slot < e.getView().getTopInventory().getSize() && slot != 11 && slot != 13) {
                    e.setCancelled(true);
                    return;
                }
            }
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!e.getView().getTitle().equals("§0[커스텀 모루]")) return;

        Inventory top = e.getView().getTopInventory();
        int slot = e.getRawSlot();
        Player player = (Player) e.getWhoClicked();

        if (slot < top.getSize()) {
            if (slot == 15) {
                // 강화 버튼 클릭 시[cite: 8]
                e.setCancelled(true);
                processUpgrade(player, top);
            } else if (slot != 11 && slot != 13) {
                // 입력 슬롯 외의 배경, 안내책 클릭 금지[cite: 8]
                e.setCancelled(true);
            }
        } else if (e.isShiftClick()) {
            // 도감 시스템과 동일하게 쉬프트 클릭 원천 차단 (복사 버그 방지)[cite: 4]
            e.setCancelled(true);
        }
    }

    // 강화 버튼을 눌렀을 때 실행되는 로직
    private void processUpgrade(Player player, Inventory top) {
        ItemStack eq = top.getItem(11);
        ItemStack book = top.getItem(13);

        if (eq == null || eq.getType().isAir()) {
            player.sendMessage("§c장비를 올려주세요.");
            return;
        }
        if (book == null || book.getType().isAir() || book.getType() != Material.ENCHANTED_BOOK) {
            player.sendMessage("§c유효한 인챈트 책을 올려주세요.");
            return;
        }

        ItemMeta bMeta = book.getItemMeta();
        if (bMeta == null) return;

        Map<String, Integer> toApply = new HashMap<>();

        // 1. 단일 인챈트 책 추출 (/인챈트 책)[cite: 8]
        NamespacedKey nameKey = new NamespacedKey(plugin, "book_enchant_name");
        NamespacedKey levelKey = new NamespacedKey(plugin, "book_enchant_level");
        if (bMeta.getPersistentDataContainer().has(nameKey, PersistentDataType.STRING)) {
            String eName = bMeta.getPersistentDataContainer().get(nameKey, PersistentDataType.STRING);
            int eLvl = bMeta.getPersistentDataContainer().getOrDefault(levelKey, PersistentDataType.INTEGER, 1);
            toApply.put(eName, eLvl);
        }

        // 2. 다중 인챈트 책 추출 (/인챈트 분리)[cite: 8]
        NamespacedKey multiKey = new NamespacedKey(plugin, "multi_enchant_data");
        if (bMeta.getPersistentDataContainer().has(multiKey, PersistentDataType.STRING)) {
            String data = bMeta.getPersistentDataContainer().get(multiKey, PersistentDataType.STRING);
            if (data != null && !data.isEmpty()) {
                for (String split : data.split(",")) {
                    String[] kv = split.split(":");
                    if (kv.length == 2) {
                        try { toApply.put(kv[0], Integer.parseInt(kv[1])); } catch (Exception ignored) {}
                    }
                }
            }
        }

        toApply.keySet().removeIf(name -> !manager.isValidEnchant(name)); // 없어진 인챈트가 섞인 책도 나머지는 쓸 수 있게 한다
        if (toApply.isEmpty()) {
            player.sendMessage("§c유효한 커스텀 인챈트 책이 아닙니다.");
            return;
        }

        // 🌟 인챈트 적용
        ItemStack result = eq.clone();
        for (Map.Entry<String, Integer> entry : toApply.entrySet()) {
            manager.applyCustomEnchant(result, entry.getKey(), entry.getValue());
        }

        // 🌟 강화 완료 후 플레이어에게 즉시 지급
        HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(result);
        for(ItemStack left : leftover.values()) {
            player.getWorld().dropItem(player.getLocation(), left); // 인벤토리가 꽉 찼다면 바닥에 드롭
        }

        // 재료 소모 처리 (슬롯 비우기)
        top.setItem(11, null);
        top.setItem(13, null);

        // 성공 사운드 및 메시지
        player.playSound(player.getLocation(), org.bukkit.Sound.BLOCK_ANVIL_USE, 1f, 1f);
        player.sendMessage("§a성공적으로 인챈트를 강화했습니다!");
    }

    // 모루를 강제로 닫을 때 빈칸에 둔 아이템 반환 로직[cite: 8]
    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (e.getView().getTitle().equals("§0[커스텀 모루]")) {
            returnInputs((Player) e.getPlayer(), e.getView().getTopInventory());
        }
    }

    // 플러그인이 꺼지는 중에는 InventoryCloseEvent를 받지 못하므로 열려 있는 모루를 직접 정리한다.
    public void shutdown() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getOpenInventory().getTitle().equals("§0[커스텀 모루]")) continue;
            returnInputs(p, p.getOpenInventory().getTopInventory());
            p.closeInventory();
        }
    }

    // 올려둔 장비와 책을 돌려주고, 인벤토리에 못 들어간 나머지는 발밑에 떨어뜨린다.
    private void returnInputs(Player p, Inventory top) {
        for (int slot : new int[]{11, 13}) {
            ItemStack item = top.getItem(slot);
            if (item == null || item.getType().isAir()) continue;
            top.setItem(slot, null);

            // 사망으로 창이 닫힌 경우 인벤토리에 넣으면 곧바로 비워지므로 바닥에 떨어뜨린다.
            if (p.isDead()) {
                p.getWorld().dropItem(p.getLocation(), item);
                continue;
            }
            for (ItemStack left : p.getInventory().addItem(item).values()) {
                p.getWorld().dropItem(p.getLocation(), left);
            }
        }
    }
}