package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgItem.craft.DismantleService;
import org.rpg.rpgItem.item.ItemText;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 분해할 장비를 자기 인벤토리에서 고르는 창. 아이템은 옮기지 않고 복사본만 보여 준다. */
final class DismantleMenu extends Menu {

    private static final int MAX = 45;
    private static final int DISMANTLE_SLOT = 49;
    /** 인벤토리와 핫바. 그 뒤의 칸은 입고 있는 장비다. */
    private static final int STORAGE_SIZE = 36;

    private final Menus menus;
    /** 인벤토리 칸과 고를 때의 아이템. */
    private final Map<Integer, ItemStack> selected = new LinkedHashMap<>();

    DismantleMenu(Menus menus) {
        super(menus.plugin(), 6, "§8분해");
        this.menus = menus;
    }

    @Override
    protected void draw(Player player) {
        int slot = 0;
        for (ItemStack item : selected.values()) set(slot++, Icons.with(item, List.of("§e클릭하면 뺍니다.")));

        List<String> lines = new ArrayList<>();
        if (selected.isEmpty()) {
            lines.add("§7아래 인벤토리에서 장비를 클릭해 고르세요.");
        } else {
            DismantleService.Yield result = menus.dismantles().preview(selected.values());
            lines.add("§f받는 것");
            lines.add(" §6" + result.money() + "원");
            result.materials().forEach((id, amount) ->
                    lines.add(" " + ItemText.name(menus.content().get(), menus.content().get().item(id)) + " §f" + amount + "개"));
            if (selected.values().stream().anyMatch(menus.items()::isBound)) lines.add("§7거래 불가 장비는 아무것도 주지 않고 사라집니다.");
            lines.add("§c장비에 넣은 룬은 사라집니다.");
        }
        set(DISMANTLE_SLOT, button(Material.GRINDSTONE, "§a분해하기 (" + selected.size() + "개)", lines));
    }

    @Override
    protected void onOwnClick(Player player, int slot, ClickType click) {
        if (slot >= STORAGE_SIZE) return;
        if (selected.remove(slot) == null) {
            ItemStack item = player.getInventory().getItem(slot);
            if (menus.items().equipment(item) == null || selected.size() >= MAX) return;
            selected.put(slot, item.clone());
        }
        refresh(player);
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot < selected.size()) {
            selected.remove(List.copyOf(selected.keySet()).get(slot));
            refresh(player);
        } else if (slot == DISMANTLE_SLOT && !selected.isEmpty()) {
            boolean valuable = selected.values().stream()
                    .anyMatch(item -> menus.items().equipment(item).grade().compareTo(Grade.EPIC) >= 0);
            if (!valuable) {
                dismantle(player);
                return;
            }
            new ConfirmMenu(plugin(), "§8분해 확인", "§c영웅 이상의 장비가 들어 있습니다.",
                    List.of("§7분해한 장비는 되돌릴 수 없습니다."), () -> dismantle(player), () -> open(player)).open(player);
        }
    }

    private void dismantle(Player player) {
        if (menus.dismantles().dismantle(player, selected)) player.playSound(player.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 1, 1);
        selected.clear();
        open(player);
    }
}
