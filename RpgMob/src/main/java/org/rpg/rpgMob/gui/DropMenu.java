package org.rpg.rpgMob.gui;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.MappedNode;
import org.rpg.rpgCore.settings.Node;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgCore.settings.SettingsMenu;
import org.rpg.rpgMob.content.Drop;
import org.rpg.rpgMob.link.ItemNames;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** 관리자가 드롭을 고치는 창. 바꿀 때마다 바로 저장한다. 아이템은 창에 옮기지 않고 자기 인벤토리에서 클릭해 고른다. */
public final class DropMenu extends Menu {

    private static final String DROPS = "drops";
    private static final int MAX_DROPS = 45;
    private static final int HELP_SLOT = 47;
    private static final int BACK_SLOT = 49;
    private static final double DEFAULT_CHANCE = 10;
    private static final double SMALL_STEP = 0.1;
    private static final double BIG_STEP = 10;
    private static final int MAX_AMOUNT = 10_000;

    /** 자세히 창에서는 아이템을 늘 목록으로, 개수를 늘 [최소, 최대]로 본다. */
    private static final List<Field> DETAILS = List.of(
            Fields.items("items", "아이템", "여러 개면 떨어질 때마다 하나를 고릅니다."),
            Fields.decimal("chance", "확률(%)", DEFAULT_CHANCE, SMALL_STEP, 0, 100),
            Fields.range("amount", "개수", 1, MAX_AMOUNT),
            Fields.choice("luck", "행운으로 늘어나는 것", "amount", () -> Fields.options("amount", "개수", "chance", "확률", "none", "없음")));

    private final Editing editing;
    private final ItemNames items;
    private final Node node;
    private final Runnable back;

    /**
     * @param node 드롭이 적힌 몬스터나 사냥터
     * @param back 뒤로 갈 때 할 일. 없으면 null
     */
    public DropMenu(Editing editing, ItemNames items, String title, Node node, Runnable back) {
        super(editing.plugin(), 6, title);
        this.editing = editing;
        this.items = items;
        this.node = node;
        this.back = back;
    }

    /** 창을 연 사이에 지워졌으면 비어 있다. */
    private List<Drop> current() {
        ConfigurationSection now = node.get();
        return now == null ? List.of() : Drop.parseAll(now.getList(DROPS));
    }

    @Override
    protected void draw(Player player) {
        List<Drop> list = current();
        for (int i = 0; i < Math.min(MAX_DROPS, list.size()); i++) set(i, icon(list.get(i)));
        if (back != null) set(BACK_SLOT, button(Material.OAK_DOOR, "§f뒤로", List.of()));
        set(HELP_SLOT, button(Material.BOOK, "§f사용법", List.of("§7아래 인벤토리의 아이템을 클릭하면", "§7그 묶음의 개수로 추가됩니다.", "§7아이템은 사라지지 않고, 바꾸면 바로 저장됩니다.",
                "", "§f왼쪽 / 오른쪽 §7확률 +1% / -1% (1% 이하는 0.1%)", "§f쉬프트 + 왼쪽 / 오른쪽 §7확률 +10% / -10%", "§f버리기 키(Q) §7목록에서 빼기", "§f양손 바꾸기 키(F) §7행운을 적용하는 방법",
                "§f숫자 키 §7자세히: 개수, 정확한 확률, 여러 아이템 중 하나")));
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
        ItemStack copy = item.clone();
        change(player, list -> {
            if (list.size() >= MAX_DROPS) throw new IllegalArgumentException(MAX_DROPS + "개까지 넣을 수 있습니다.");
            list.add(new Drop(List.of(Fields.itemId(editing.core(), copy)), DEFAULT_CHANCE, copy.getAmount(), copy.getAmount(), Drop.Luck.AMOUNT));
        });
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot == BACK_SLOT && back != null) {
            back.run();
            return;
        }
        List<Drop> shown = current();
        if (slot >= Math.min(MAX_DROPS, shown.size())) return;
        if (click == ClickType.NUMBER_KEY) {
            new SettingsMenu(editing, "§8드롭 자세히", new MappedNode(node.element(DROPS, slot), DropMenu::split, DropMenu::join), DETAILS, () -> open(player)).open(player);
            return;
        }
        Drop drop = shown.get(slot);
        change(player, list -> {
            if (slot >= list.size() || !list.get(slot).equals(drop)) throw new IllegalArgumentException("그사이 다른 곳에서 바뀌었습니다. 다시 눌러 주세요.");
            switch (click) {
                case LEFT -> list.set(slot, drop.withChance(drop.chance() + (drop.chance() < 1 ? SMALL_STEP : 1)));
                case RIGHT -> list.set(slot, drop.withChance(drop.chance() - (drop.chance() <= 1 ? SMALL_STEP : 1)));
                case SHIFT_LEFT -> list.set(slot, drop.withChance(drop.chance() + BIG_STEP));
                case SHIFT_RIGHT -> list.set(slot, drop.withChance(drop.chance() - BIG_STEP));
                case DROP, CONTROL_DROP -> list.remove(slot);
                case SWAP_OFFHAND -> list.set(slot, drop.withLuck(drop.luck().next()));
                default -> { }
            }
        });
    }

    private void change(Player player, Consumer<List<Drop>> change) {
        editing.run(player, () -> node.change(section -> {
            List<Drop> list = Drop.parseAll(section.getList(DROPS));
            change.accept(list);
            section.set(DROPS, list.isEmpty() ? null : list.stream().map(Drop::toMap).toList());
        }));
        refresh(player);
    }

    private static ConfigurationSection split(ConfigurationSection raw) {
        Drop drop = Drop.parse(Sections.toMap(raw));
        ConfigurationSection result = Sections.fromMap(drop.toMap());
        result.set("item", null);
        result.set("items", drop.items());
        result.set("amount", List.of(drop.min(), drop.max()));
        return result;
    }

    private static void join(ConfigurationSection raw, ConfigurationSection edited) {
        List<Object> amount = Sections.list(edited, "amount");
        ConfigurationSection copy = Sections.copy(edited);
        copy.set("amount", amount.get(0) + "~" + amount.get(1));
        Drop drop = Drop.parse(Sections.toMap(copy));
        raw.getKeys(false).forEach(key -> raw.set(key, null));
        drop.toMap().forEach(raw::set);
    }
}
