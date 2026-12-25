package org.rpg.rpgCore.settings;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.api.RpgCoreApi;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** RpgCore의 조건이나 보상 목록을 고치는 창. */
public final class EntryListMenu extends TypedListMenu {

    private static final String LIST = "list";
    private static final Field NOT = Fields.toggle("not", "반대로", false, "켜면 이 조건을 만족하지 않아야 합니다.");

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
        super(editing, kind.noun, title, new Node() {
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
        }, path, () -> kind.types(editing.core()), kind == EntryKind.CONDITION ? with(NOT, extra) : extra, back);
    }

    private static List<Field> with(Field first, List<Field> rest) {
        List<Field> all = new ArrayList<>(List.of(first));
        all.addAll(rest);
        return all;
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
}
