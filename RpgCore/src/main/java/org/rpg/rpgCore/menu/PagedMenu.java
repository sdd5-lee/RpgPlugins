package org.rpg.rpgCore.menu;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;

/** 45개씩 넘겨 보며 하나를 고르는 창. 맨 아랫줄에서 이전, 뒤로, 다음을 뺀 칸은 {@link #drawExtra}로 쓴다. */
public abstract class PagedMenu<T> extends Menu {

    private static final int PAGE_SIZE = 45;
    private static final int PREVIOUS_SLOT = 45;
    private static final int BACK_SLOT = 49;
    private static final int NEXT_SLOT = 53;

    private final Runnable back;
    private int page;
    /** 지금 보이는 칸. 그사이 목록이 바뀌어도 누른 것을 그대로 가리킨다. */
    private List<T> shown = List.of();

    /** @param back 뒤로 버튼을 눌렀을 때 할 일. null이면 버튼이 나오지 않는다 */
    protected PagedMenu(Plugin plugin, String title, Runnable back) {
        super(plugin, 6, title);
        this.back = back;
    }

    protected abstract List<T> entries(Player player);

    protected abstract ItemStack icon(Player player, T entry);

    protected abstract void onPick(Player player, T entry, ClickType click);

    /** 맨 아랫줄의 46, 47, 48, 50, 51, 52번 칸을 채운다. */
    protected void drawExtra(Player player) {
    }

    /** 맨 아랫줄에서 이전, 뒤로, 다음이 아닌 칸을 눌렀을 때. */
    protected void onExtra(Player player, int slot, ClickType click) {
    }

    @Override
    protected final void draw(Player player) {
        List<T> all = entries(player);
        int lastPage = Math.max(0, (all.size() - 1) / PAGE_SIZE);
        page = Math.clamp(page, 0, lastPage);
        shown = List.copyOf(all.subList(page * PAGE_SIZE, Math.min(all.size(), (page + 1) * PAGE_SIZE)));
        for (int i = 0; i < shown.size(); i++) set(i, icon(player, shown.get(i)));
        if (page > 0) set(PREVIOUS_SLOT, button(Material.ARROW, "§f이전 쪽", List.of()));
        if (page < lastPage) set(NEXT_SLOT, button(Material.ARROW, "§f다음 쪽", List.of()));
        if (back != null) set(BACK_SLOT, button(Material.OAK_DOOR, "§f뒤로", List.of()));
        drawExtra(player);
    }

    @Override
    protected final void onClick(Player player, int slot, ClickType click) {
        if (slot < PAGE_SIZE) {
            if (slot < shown.size()) onPick(player, shown.get(slot), click);
        } else if (slot == PREVIOUS_SLOT || slot == NEXT_SLOT) {
            page += slot == NEXT_SLOT ? 1 : -1;
            refresh(player);
        } else if (slot == BACK_SLOT) {
            if (back != null) back.run();
        } else {
            onExtra(player, slot, click);
        }
    }

    /** 목록을 거르는 조건이 바뀌었을 때 처음부터 보여 준다. */
    protected final void toFirstPage() {
        page = 0;
    }

    /** 새로 추가한 것이 보이게 마지막 쪽으로 간다. */
    protected final void toLastPage() {
        page = Integer.MAX_VALUE;
    }

    /** 다른 창이나 채팅에서 돌아올 때 최신 내용을 보여 준다. */
    public final void show(Player player) {
        if (isOpenFor(player)) refresh(player);
        else open(player);
    }
}
