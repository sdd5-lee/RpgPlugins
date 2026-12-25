package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.craft.RuneService;
import org.rpg.rpgItem.item.ItemText;

import java.util.List;

/** 장비에 룬을 넣고, 룬을 합치는 창. 아이템은 옮기지 않고 자기 인벤토리에서 고른다. */
final class RuneMenu extends Menu {

    private static final int EQUIPMENT_SLOT = 11;
    private static final int INSERT_SLOT = 13;
    private static final int RUNE_SLOT = 15;
    private static final int FIRST_CURRENT_SLOT = 18;
    private static final int MERGE_SLOT = 26;
    private static final int STORAGE_SIZE = 36;
    private static final int NONE = -1;

    private final Menus menus;
    private int equipmentAt = NONE;
    private ItemStack equipment;
    private int runeAt = NONE;
    private ItemStack rune;
    /** 칸이 다 찼을 때 바꾸려고 고른 룬. */
    private String chosen;

    RuneMenu(Menus menus) {
        super(menus.plugin(), 3, "§8룬");
        this.menus = menus;
    }

    @Override
    protected void draw(Player player) {
        set(EQUIPMENT_SLOT, equipment != null ? equipment.clone()
                : button(Material.ARMOR_STAND, "§f장비", List.of("§7아래 인벤토리에서 장비를 클릭하세요.", "§7입고 있는 장비는 벗어야 합니다.")));
        set(RUNE_SLOT, rune != null ? Icons.amount(rune.clone(), 1)
                : button(Material.AMETHYST_CLUSTER, "§f룬", List.of("§7아래 인벤토리에서 룬을 클릭하세요.")));

        List<String> current = currentRunes();
        for (int i = 0; i < current.size() && FIRST_CURRENT_SLOT + i < MERGE_SLOT; i++) {
            ItemDef def = menus.content().get().item(current.get(i));
            String name = def == null ? "§8(없어진 룬)" : ItemText.name(menus.content().get(), def);
            boolean picked = current.get(i).equals(chosen);
            set(FIRST_CURRENT_SLOT + i, button(picked ? Material.RED_DYE : Material.GRAY_DYE, name,
                    List.of(picked ? "§c새 룬을 넣으면 사라집니다." : "§7칸이 다 찼을 때 클릭하면 이 룬을 바꿉니다.")));
        }
        if (equipment != null && rune != null) set(INSERT_SLOT, insertButton());
        set(MERGE_SLOT, button(Material.CRAFTING_TABLE, "§d룬 합치기",
                List.of("§7고른 룬 " + RuneService.MERGE_COUNT + "개를 다음 단계 1개로 바꿉니다.")));
    }

    private ItemStack insertButton() {
        RuneService.Check check = menus.runes().check(equipment, rune, chosen);
        if (check.problem() != null) return button(Material.BARRIER, "§c넣을 수 없습니다", List.of("§7" + check.problem()));
        if (check.mustChoose()) {
            return button(Material.YELLOW_DYE, "§e룬 칸이 다 찼습니다", List.of("§7아래 줄에서 바꿀 룬을 클릭하세요."));
        }
        return button(Material.LIME_DYE, "§a룬 넣기", check.replaced() == null ? List.of("§7실패하지 않습니다.")
                : List.of("§c사라지는 룬: " + name(check.replaced())));
    }

    private String name(String runeId) {
        ItemDef def = menus.content().get().item(runeId);
        return def == null ? "없어진 룬" : ItemText.name(menus.content().get(), def);
    }

    private List<String> currentRunes() {
        return equipment == null ? List.of() : menus.items().data(equipment).runes();
    }

    @Override
    protected void onOwnClick(Player player, int slot, ClickType click) {
        if (slot >= STORAGE_SIZE) return;
        ItemStack item = player.getInventory().getItem(slot);
        ItemDef def = menus.items().def(item);
        if (def instanceof ItemDef.Equipment) {
            equipmentAt = slot;
            equipment = item.clone();
            chosen = null;
        } else if (def instanceof ItemDef.Rune) {
            runeAt = slot;
            rune = item.clone();
        } else {
            return;
        }
        refresh(player);
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        List<String> current = currentRunes();
        if (slot >= FIRST_CURRENT_SLOT && slot < FIRST_CURRENT_SLOT + current.size()) {
            chosen = current.get(slot - FIRST_CURRENT_SLOT);
            refresh(player);
        } else if (slot == MERGE_SLOT) {
            if (menus.runes().merge(player, rune)) player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1, 1);
            reselect(player);
        } else if (slot == INSERT_SLOT && equipment != null && rune != null) {
            RuneService.Check check = menus.runes().check(equipment, rune, chosen);
            if (check.problem() != null || check.mustChoose()) return;
            if (check.replaced() == null) {
                insert(player);
                return;
            }
            new ConfirmMenu(plugin(), "§8룬 바꾸기", "§c사라지는 룬: " + name(check.replaced()),
                    List.of("§7사라진 룬은 돌려받을 수 없습니다."), () -> insert(player), () -> open(player)).open(player);
        }
    }

    private void insert(Player player) {
        if (menus.runes().insert(player, equipmentAt, equipment, runeAt, rune, chosen)) {
            player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1, 1);
        }
        chosen = null;
        reselect(player);
    }

    /** 바뀐 아이템으로 다시 맞춘다. 없어졌으면 고르지 않은 상태로 돌린다. */
    private void reselect(Player player) {
        equipment = equipmentAt == NONE ? null : copyIf(player.getInventory().getItem(equipmentAt), ItemDef.Equipment.class);
        rune = runeAt == NONE ? null : copyIf(player.getInventory().getItem(runeAt), ItemDef.Rune.class);
        if (isOpenFor(player)) refresh(player);
        else open(player);
    }

    private ItemStack copyIf(ItemStack item, Class<? extends ItemDef> type) {
        return type.isInstance(menus.items().def(item)) ? item.clone() : null;
    }
}
