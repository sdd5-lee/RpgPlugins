package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.Menu;

import java.util.List;

/** 45개씩 넘겨 보며 하나를 고르는 창. */
abstract class PagedMenu<T> extends Menu {

    private static final int PAGE_SIZE = 45;
    private static final int PREVIOUS_SLOT = 45;
    static final int BACK_SLOT = 49;
    private static final int NEXT_SLOT = 53;

    final Menus menus;
    int page;
    /** 지금 보이는 칸. 그사이 목록이 바뀌어도 누른 것을 그대로 가리킨다. */
    private List<T> shown = List.of();

    PagedMenu(Menus menus, String title, int page) {
        super(menus.plugin(), 6, title);
        this.menus = menus;
        this.page = page;
    }

    abstract List<T> entries();

    abstract ItemStack icon(Player player, T entry);

    abstract void onPick(Player player, T entry, ClickType click);

    /** 뒤로 갈 창이 있으면 연다. 없으면 버튼이 나오지 않는다. */
    Runnable back(Player player) {
        return null;
    }

    @Override
    protected void draw(Player player) {
        List<T> all = entries();
        int lastPage = Math.max(0, (all.size() - 1) / PAGE_SIZE);
        page = Math.clamp(page, 0, lastPage);
        shown = List.copyOf(all.subList(page * PAGE_SIZE, Math.min(all.size(), (page + 1) * PAGE_SIZE)));
        for (int i = 0; i < shown.size(); i++) set(i, icon(player, shown.get(i)));
        if (page > 0) set(PREVIOUS_SLOT, button(Material.ARROW, "§f이전 쪽", List.of()));
        if (page < lastPage) set(NEXT_SLOT, button(Material.ARROW, "§f다음 쪽", List.of()));
        if (back(player) != null) set(BACK_SLOT, button(Material.OAK_DOOR, "§f뒤로", List.of()));
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot < shown.size()) {
            onPick(player, shown.get(slot), click);
        } else if (slot == PREVIOUS_SLOT || slot == NEXT_SLOT) {
            page += slot == NEXT_SLOT ? 1 : -1;
            refresh(player);
        } else if (slot == BACK_SLOT && back(player) != null) {
            back(player).run();
        }
    }
}
