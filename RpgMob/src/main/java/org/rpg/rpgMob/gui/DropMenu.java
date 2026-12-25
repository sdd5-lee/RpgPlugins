package org.rpg.rpgMob.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgMob.content.DefinitionStore;
import org.rpg.rpgMob.content.Drop;
import org.rpg.rpgMob.link.ItemNames;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** 관리자가 드롭을 고치는 창. 바꿀 때마다 바로 저장한다. 아이템은 창에 옮기지 않고 자기 인벤토리에서 클릭해 고른다. */
public final class DropMenu<T> extends Menu {

    private static final int MAX_DROPS = 45;
    private static final int HELP_SLOT = 49;
    private static final double DEFAULT_CHANCE = 10;
    private static final double SMALL_STEP = 0.1;
    private static final double BIG_STEP = 10;

    private final DefinitionStore<T> store;
    private final String id;
    private final Function<T, List<Drop>> drops;
    private final ItemNames items;

    public DropMenu(Plugin plugin, DefinitionStore<T> store, String id, Function<T, List<Drop>> drops, ItemNames items) {
        super(plugin, 6, "§8드롭: " + id);
        this.store = store;
        this.id = id;
        this.drops = drops;
        this.items = items;
    }

    /** 창을 연 사이에 지워졌으면 비어 있다. */
    private List<Drop> current() {
        T value = store.get(id);
        return value == null ? List.of() : drops.apply(value);
    }

    @Override
    protected void draw(Player player) {
        List<Drop> list = current();
        for (int i = 0; i < Math.min(MAX_DROPS, list.size()); i++) set(i, icon(list.get(i)));
        set(HELP_SLOT, button(Material.BOOK, "§f사용법", List.of("§7아래 인벤토리의 아이템을 클릭하면", "§7그 묶음의 개수로 추가됩니다.", "§7아이템은 사라지지 않고, 바꾸면 바로 저장됩니다.",
                "", "§f왼쪽 / 오른쪽 §7확률 +1% / -1% (1% 이하는 0.1%)", "§f쉬프트 + 왼쪽 / 오른쪽 §7확률 +10% / -10%", "§f버리기 키(Q) §7목록에서 빼기", "§f양손 바꾸기 키(F) §7행운을 적용하는 방법")));
    }

    private ItemStack icon(Drop drop) {
        String name = drop.items().getFirst();
        ItemStack icon;
        if (items.exists(name)) icon = items.create(name, 1).getFirst();
        else icon = button(Material.BARRIER, "§c없는 아이템: " + name, List.of());
        ItemMeta meta = icon.getItemMeta();
        List<String> lore = new ArrayList<>();
        if (drop.items().size() > 1) lore.add("§f" + drop.items().size() + "가지 중 하나");
        lore.add("§f확률 §e" + drop.chance() + "%");
        lore.add("§f개수 §e" + (drop.min() == drop.max() ? drop.min() : drop.min() + "~" + drop.max()));
        lore.add("§f행운 §e" + drop.luck().displayName());
        lore.add("§8" + name);
        meta.setLore(lore);
        icon.setItemMeta(meta);
        return icon;
    }

    @Override
    protected void onOwnClick(Player player, int slot, ClickType click) {
        ItemStack item = player.getInventory().getItem(slot);
        if (item == null || item.getType().isAir()) return;
        String name = items.of(item);
        if (name == null) {
            player.sendMessage("§c[드롭] 이름이나 옵션을 바꾼 바닐라 아이템은 넣을 수 없습니다. /장비관리 재료등록으로 먼저 등록해 주세요.");
            return;
        }
        List<Drop> list = new ArrayList<>(current());
        if (list.size() >= MAX_DROPS) {
            player.sendMessage("§c[드롭] " + MAX_DROPS + "개까지 넣을 수 있습니다.");
            return;
        }
        list.add(new Drop(List.of(name), DEFAULT_CHANCE, item.getAmount(), item.getAmount(), Drop.Luck.AMOUNT));
        save(player, list);
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        List<Drop> list = new ArrayList<>(current());
        if (slot >= Math.min(MAX_DROPS, list.size())) return;
        Drop drop = list.get(slot);
        switch (click) {
            case LEFT -> list.set(slot, drop.withChance(drop.chance() + (drop.chance() < 1 ? SMALL_STEP : 1)));
            case RIGHT -> list.set(slot, drop.withChance(drop.chance() - (drop.chance() <= 1 ? SMALL_STEP : 1)));
            case SHIFT_LEFT -> list.set(slot, drop.withChance(drop.chance() + BIG_STEP));
            case SHIFT_RIGHT -> list.set(slot, drop.withChance(drop.chance() - BIG_STEP));
            case DROP, CONTROL_DROP -> list.remove(slot);
            case SWAP_OFFHAND -> list.set(slot, drop.withLuck(drop.luck().next()));
            default -> {
                return;
            }
        }
        save(player, list);
    }

    private void save(Player player, List<Drop> list) {
        try {
            store.setDrops(id, list);
        } catch (IllegalArgumentException e) {
            player.sendMessage("§c[드롭] " + e.getMessage());
        }
        refresh(player);
    }
}
