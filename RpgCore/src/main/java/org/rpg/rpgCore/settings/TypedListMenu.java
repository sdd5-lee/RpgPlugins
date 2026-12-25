package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/** 칸마다 종류(type)가 다르고, 종류마다 입력할 것이 다른 목록. */
public class TypedListMenu extends ElementListMenu {

    private final String noun;
    private final Supplier<? extends Collection<EntryType>> types;
    private final List<Field> extra;

    /** @param extra 종류와 상관없이 칸마다 더 적는 값 */
    public TypedListMenu(Editing editing, String noun, String title, Node node, String path, Supplier<? extends Collection<EntryType>> types,
                         List<Field> extra, Runnable back) {
        super(editing, title, node, path, new ElementType(noun, Material.PAPER, now -> find(types.get(), now).name(),
                now -> fields(types.get(), now, extra), draft -> {
        }), back);
        this.noun = noun;
        this.types = types;
        this.extra = extra;
    }

    /** 등록되지 않은 종류면 직접 적는 칸만 있는 것을 준다. */
    static EntryType find(Collection<EntryType> types, ConfigurationSection entry) {
        String id = entry.getString("type", "");
        return types.stream().filter(type -> type.id().equals(id)).findFirst().orElseGet(() -> EntryType.raw(id));
    }

    private static List<Field> fields(Collection<EntryType> types, ConfigurationSection now, List<Field> extra) {
        List<Field> fields = new ArrayList<>(find(types, now).fields());
        fields.addAll(extra);
        return fields;
    }

    @Override
    protected ItemStack icon(ConfigurationSection entry) {
        EntryType type = find(types.get(), entry);
        ItemStack look = button(type.icon(), "", List.of());
        if (entry.isString("item")) {
            try {
                look = editing.core().createItems(entry.getString("item"), 1).getFirst();
            } catch (IllegalArgumentException e) {
                look = button(Material.BARRIER, "", List.of());
            }
        }
        ItemMeta meta = look.getItemMeta();
        meta.setDisplayName("§f" + type.name());
        meta.setLore(Fields.summary(fields(types.get(), entry, extra), entry));
        look.setItemMeta(meta);
        return look;
    }

    @Override
    protected void edit(Player player, ConfigurationSection now, Node element) {
        EntryType type = find(types.get(), now);
        Editing guarded = editing.with(type.permission());
        if (guarded.checks(player)) {
            new SettingsMenu(guarded, "§8" + type.name(), element, section -> fields(types.get(), section, extra), () -> show(player)).open(player);
        }
    }

    @Override
    protected void add(Player player) {
        new TypeMenu(() -> show(player)).open(player);
    }

    private void add(Player player, EntryType type) {
        ConfigurationSection draft = Sections.copy(null);
        draft.set("type", type.id());
        draft(player, editing.with(type.permission()), type.name(), new DraftNode(draft), section -> fields(types.get(), section, extra));
    }

    /** 새로 넣을 종류를 고르는 창. */
    private final class TypeMenu extends PagedMenu<EntryType> {

        private TypeMenu(Runnable back) {
            super(editing.plugin(), "§8더할 " + noun, back);
        }

        @Override
        protected List<EntryType> entries(Player player) {
            return types.get().stream().filter(type -> editing.with(type.permission()).allows(player)).toList();
        }

        @Override
        protected ItemStack icon(Player player, EntryType type) {
            return button(type.icon(), "§f" + type.name(), List.of("§8" + type.id()));
        }

        @Override
        protected void onPick(Player player, EntryType type, ClickType click) {
            add(player, type);
        }
    }
}
