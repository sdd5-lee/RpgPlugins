package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.IntStream;

/** 순서가 있고 이름이 없는 항목의 목록. */
public class ElementListMenu extends PagedMenu<ElementListMenu.Element> {

    protected static final int ADD_SLOT = 51;

    protected record Element(int index, Object raw) {
    }

    protected final Editing editing;
    private final Node node;
    private final String path;
    private final ElementType type;

    public ElementListMenu(Editing editing, String title, Node node, String path, ElementType type, Runnable back) {
        super(editing.plugin(), title, back);
        this.editing = editing;
        this.node = node;
        this.path = path;
        this.type = type;
    }

    @Override
    protected final List<Element> entries(Player player) {
        ConfigurationSection now = node.get();
        List<Object> all = now == null ? List.of() : Sections.list(now, path);
        return IntStream.range(0, all.size()).mapToObj(index -> new Element(index, all.get(index))).toList();
    }

    @Override
    protected final ItemStack icon(Player player, Element element) {
        if (!(element.raw() instanceof Map<?, ?> map)) return Menu.button(Material.BARRIER, "§c형식이 잘못된 항목", List.of("§f" + element.raw(), "§8Q: 지우기"));
        return Icons.with(icon(Sections.fromMap(map)), "§e클릭: 고치기 · Q: 지우기", "§8쉬프트+왼쪽/오른쪽: 순서 바꾸기");
    }

    protected ItemStack icon(ConfigurationSection element) {
        return Menu.button(type.icon(), "§f" + type.title().apply(element), Fields.summary(type.fields().apply(element), element));
    }

    @Override
    protected void drawExtra(Player player) {
        set(ADD_SLOT, button(Material.LIME_CONCRETE, "§a" + type.noun() + " 더하기", List.of()));
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot == ADD_SLOT) add(player);
    }

    @Override
    protected final void onPick(Player player, Element element, ClickType click) {
        if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) {
            change(player, all -> all.remove(find(all, element)));
        } else if (click.isShiftClick()) {
            change(player, all -> {
                int from = find(all, element);
                int to = Math.clamp(from + (click.isRightClick() ? 1 : -1), 0, all.size() - 1);
                all.add(to, all.remove(from));
            });
        } else if (element.raw() instanceof Map<?, ?> map) {
            edit(player, Sections.fromMap(map), new ElementNode(node, path, element.index(), element.raw()));
        }
    }

    private static int find(List<Object> all, Element element) {
        if (element.index() >= all.size() || !all.get(element.index()).equals(element.raw())) {
            throw new IllegalArgumentException("그사이 다른 곳에서 바뀌었습니다. 다시 골라 주세요.");
        }
        return element.index();
    }

    protected interface ListChange {
        void apply(List<Object> all);
    }

    /** 비면 파일에서 지운다. */
    private void change(ListChange change) {
        node.change(section -> {
            List<Object> all = Sections.list(section, path);
            change.apply(all);
            section.set(path, all.isEmpty() ? null : all);
        });
    }

    protected final void change(Player player, ListChange change) {
        SettingsMenu.guard(editing, player, () -> change(change));
        show(player);
    }

    /** 고치는 창을 연다. */
    protected void edit(Player player, ConfigurationSection now, Node element) {
        new SettingsMenu(editing, "§8" + type.noun(), element, type.fields(), () -> show(player)).open(player);
    }

    protected void add(Player player) {
        ConfigurationSection draft = Sections.copy(null);
        type.template().accept(draft);
        draft(player, editing, type.noun(), new DraftNode(draft), type.fields());
    }

    /** 새 항목의 값을 먼저 채우게 하고, 더하기를 눌러야 목록에 넣는다. */
    protected final void draft(Player player, Editing editing, String title, Node draft, Function<ConfigurationSection, List<Field>> fields) {
        fields.apply(draft.get()).forEach(field -> field.fill(draft.get()));
        new SettingsMenu(editing, "§8새 " + title, draft, fields, () -> show(player))
                .withAction(button(Material.LIME_CONCRETE, "§a더하기", List.of("§7지금 값으로 목록에 넣습니다.")), viewer -> {
                    change(all -> all.add(Sections.toMap(draft.get())));
                    toLastPage();
                    show(viewer);
                }).open(player);
    }
}
