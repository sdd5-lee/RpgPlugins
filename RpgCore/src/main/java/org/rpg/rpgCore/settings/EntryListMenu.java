package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** RpgCore의 조건이나 보상 목록을 고치는 창. */
public final class EntryListMenu extends ElementListMenu {

    private static final String LIST = "list";

    private final EntryKind kind;
    private final List<Field> extra;

    /**
     * 설정 파일이 아닌 곳에 있는 목록을 고친다.
     *
     * @param current 지금 목록
     * @param save    바뀔 때마다 새 목록을 받는다. {@link IllegalArgumentException}을 던지면 이유를 알리고 바꾸지 않는다
     */
    public EntryListMenu(Editing editing, EntryKind kind, String title, Supplier<? extends List<?>> current,
                         Consumer<List<Map<String, Object>>> save, Runnable back) {
        this(editing, kind, title, new Node() {
            @Override
            public ConfigurationSection get() {
                ConfigurationSection section = Sections.copy(null);
                section.set(LIST, current.get());
                return section;
            }

            @Override
            public void change(Consumer<ConfigurationSection> edit) {
                ConfigurationSection section = get();
                edit.accept(section);
                List<Map<String, Object>> next = new ArrayList<>();
                for (Object raw : Sections.list(section, LIST)) if (raw instanceof Map<?, ?> map) next.add(plain(map));
                save.accept(next);
            }
        }, LIST, List.of(), back);
    }

    /** @param extra 조건이나 보상마다 모듈이 더 적는 값. RpgCore가 검사할 때는 뺀다 */
    public EntryListMenu(Editing editing, EntryKind kind, String title, Node node, String path, List<Field> extra, Runnable back) {
        super(editing, title, new Node() {
            @Override
            public ConfigurationSection get() {
                return node.get();
            }

            @Override
            public void change(Consumer<ConfigurationSection> edit) {
                node.change(section -> {
                    boolean wasValid = problem(editing.core(), kind, Sections.list(section, path), extra) == null;
                    edit.accept(section);
                    IllegalArgumentException problem = problem(editing.core(), kind, Sections.list(section, path), extra);
                    // 전부터 잘못 적혀 있던 목록은 하나씩 고칠 수 있게 둔다
                    if (wasValid && problem != null) throw problem;
                });
            }
        }, path, new ElementType(kind.noun, Material.PAPER, now -> kind.type(editing.core(), now.getString("type", "")).name(),
                now -> fields(editing.core(), kind, now, extra), draft -> {
        }), back);
        this.kind = kind;
        this.extra = extra;
    }

    private static Map<String, Object> plain(Map<?, ?> map) {
        Map<String, Object> result = new LinkedHashMap<>();
        map.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }

    /** 잘못된 곳이 없으면 null. */
    private static IllegalArgumentException problem(RpgCoreApi core, EntryKind kind, List<Object> entries, List<Field> extra) {
        if (entries.isEmpty()) return null;
        List<Object> stripped = new ArrayList<>();
        for (Object raw : entries) {
            if (raw instanceof Map<?, ?> map) {
                Map<String, Object> copy = plain(map);
                for (Field field : extra) if (field instanceof ValueField value) copy.remove(value.path);
                stripped.add(copy);
            } else {
                stripped.add(raw);
            }
        }
        try {
            kind.check(core, stripped);
            return null;
        } catch (IllegalArgumentException e) {
            return e;
        }
    }

    private static List<Field> fields(RpgCoreApi core, EntryKind kind, ConfigurationSection now, List<Field> extra) {
        List<Field> fields = new ArrayList<>(kind.type(core, now.getString("type", "")).fields());
        if (kind == EntryKind.CONDITION) fields.add(Fields.toggle("not", "반대로", false, "켜면 이 조건을 만족하지 않아야 합니다."));
        fields.addAll(extra);
        return fields;
    }

    @Override
    protected ItemStack icon(ConfigurationSection entry) {
        EntryType type = kind.type(editing.core(), entry.getString("type", ""));
        ItemStack look = button(type.icon(), "", List.of());
        if (entry.isString("item")) {
            try {
                look = editing.core().createItems(entry.getString("item"), 1).getFirst();
            } catch (IllegalArgumentException e) {
                look = button(Material.BARRIER, "", List.of());
            }
        }
        var meta = look.getItemMeta();
        meta.setDisplayName("§f" + type.name());
        meta.setLore(Fields.summary(fields(editing.core(), kind, entry, extra), entry));
        look.setItemMeta(meta);
        return look;
    }

    @Override
    protected void edit(Player player, ConfigurationSection now, Node element) {
        EntryType type = kind.type(editing.core(), now.getString("type", ""));
        Editing guarded = editing.with(type.permission());
        if (!guarded.allows(player)) {
            player.sendMessage("§c[설정] 이 종류를 고칠 권한이 없습니다: " + type.permission());
            return;
        }
        new SettingsMenu(guarded, "§8" + type.name(), element, section -> fields(editing.core(), kind, section, extra), () -> show(player)).open(player);
    }

    @Override
    protected void add(Player player) {
        new TypeMenu(() -> show(player)).open(player);
    }

    private void add(Player player, EntryType type) {
        ConfigurationSection draft = Sections.copy(null);
        draft.set("type", type.id());
        draft(player, editing.with(type.permission()), type.name(), new DraftNode(draft), section -> fields(editing.core(), kind, section, extra));
    }

    /** 새로 넣을 종류를 고르는 창. */
    private final class TypeMenu extends PagedMenu<EntryType> {

        private TypeMenu(Runnable back) {
            super(editing.plugin(), "§8더할 " + kind.noun, back);
        }

        @Override
        protected List<EntryType> entries(Player player) {
            return kind.types(editing.core()).stream().filter(type -> editing.with(type.permission()).allows(player)).toList();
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
