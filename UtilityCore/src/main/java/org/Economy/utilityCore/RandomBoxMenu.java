package org.Economy.utilityCore;

import org.Economy.utilityCore.manager.RandomBoxManager;
import org.Economy.utilityCore.manager.RandomBoxManager.BoxItem;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgCore.settings.Editing;

import java.util.ArrayList;
import java.util.List;

/** 랜덤상자 하나의 구성품과 확률을 고치는 창. RpgCore가 있을 때만 불러온다. */
final class RandomBoxMenu extends PagedMenu<RandomBoxMenu.Row> {

    private static final int CONTENTS_SLOT = 47;
    private static final int GET_SLOT = 51;

    /** @param index 상자 안의 순서 */
    record Row(int index, BoxItem item) {
    }

    private final Editing editing;
    private final RandomBoxManager boxes;
    private final String box;

    RandomBoxMenu(Editing editing, RandomBoxManager boxes, String box, Runnable back) {
        super(editing.plugin(), "§8랜덤상자 " + box, back);
        this.editing = editing;
        this.boxes = boxes;
        this.box = box;
    }

    @Override
    protected List<Row> entries(Player player) {
        List<BoxItem> items = boxes.getItems(box);
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) rows.add(new Row(i, items.get(i)));
        return rows;
    }

    @Override
    protected ItemStack icon(Player player, Row row) {
        ItemStack icon = row.item().item().clone();
        ItemMeta meta = icon.getItemMeta();
        List<String> lore = meta.hasLore() ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add("§8§m------------------------");
        lore.add("§7가중치 §f" + row.item().weight() + " §7· 나올 확률 §e" + boxes.getChance(box, row.item()));
        lore.add("§8왼쪽 +1 · 오른쪽 -1 · 쉬프트 10배");
        lore.add("§8Q: 직접 입력 · F: 기본값");
        meta.setLore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    @Override
    protected void drawExtra(Player player) {
        set(CONTENTS_SLOT, button(Material.CHEST, "§a구성품 바꾸기", List.of(
                "§7아이템을 넣고 빼는 창을 엽니다. 닫으면 저장됩니다.",
                "§7소모품과 꾸미기 아이템만 넣을 수 있습니다.")));
        set(GET_SLOT, button(Material.TRAPPED_CHEST, "§a1개 받기", List.of("§7이 랜덤상자를 하나 받습니다.")));
    }

    @Override
    protected void onPick(Player player, Row row, ClickType click) {
        if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
            ChatPrompt.ask(plugin(), player, "가중치를 1부터 " + RandomBoxManager.MAX_WEIGHT + "까지의 숫자로 입력하세요.", text -> {
                editing.run(player, () -> change(row, RandomBoxManager.parseWeight(text)));
                show(player);
            }, () -> show(player));
            return;
        }
        if (click == ClickType.SWAP_OFFHAND) {
            editing.run(player, () -> change(row, RandomBoxManager.DEFAULT_WEIGHT));
        } else if (click.isLeftClick() || click.isRightClick()) {
            int step = (click.isRightClick() ? -1 : 1) * (click.isShiftClick() ? 10 : 1);
            editing.run(player, () -> change(row, row.item().weight() + step));
        }
        refresh(player);
    }

    private void change(Row row, int weight) {
        if (!boxes.setWeight(box, row.index(), row.item(), weight)) throw new IllegalArgumentException("그사이 상자의 구성품이 바뀌었습니다.");
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot == CONTENTS_SLOT) {
            editing.run(player, () -> {
                if (!boxes.exists(box)) throw new IllegalArgumentException("그사이 지워진 상자입니다: " + box);
                boxes.openEditGUI(player, box);
            });
        } else if (slot == GET_SLOT) {
            editing.run(player, () -> ItemGiver.give(player, boxes.createBoxItem(box, 1), "랜덤상자"));
        }
    }
}
