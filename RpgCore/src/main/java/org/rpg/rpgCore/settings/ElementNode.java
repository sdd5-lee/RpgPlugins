package org.rpg.rpgCore.settings;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** 목록의 한 칸. 그사이 순서가 바뀌거나 지워졌으면 다른 칸을 고치지 않고 거절한다. */
final class ElementNode implements Node {

    private final Node parent;
    private final String list;
    private final int index;
    private Object seen;

    ElementNode(Node parent, String list, int index, Object seen) {
        this.parent = parent;
        this.list = list;
        this.index = index;
        this.seen = seen;
    }

    @Override
    public ConfigurationSection get() {
        ConfigurationSection section = parent.get();
        return section == null ? null : read(Sections.list(section, list));
    }

    private ConfigurationSection read(List<Object> all) {
        return index < all.size() && all.get(index).equals(seen) && seen instanceof Map<?, ?> map ? Sections.fromMap(map) : null;
    }

    @Override
    public void change(Consumer<ConfigurationSection> edit) {
        Object[] changed = new Object[1];
        parent.change(section -> {
            List<Object> all = Sections.list(section, list);
            ConfigurationSection copy = read(all);
            if (copy == null) throw new IllegalArgumentException("그사이 다른 곳에서 바뀌었습니다. 목록에서 다시 골라 주세요.");
            edit.accept(copy);
            changed[0] = Sections.toMap(copy);
            all.set(index, changed[0]);
            section.set(list, all);
        });
        seen = changed[0];
    }
}
