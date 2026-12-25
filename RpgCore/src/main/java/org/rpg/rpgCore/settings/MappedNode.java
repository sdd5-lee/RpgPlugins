package org.rpg.rpgCore.settings;

import org.bukkit.configuration.ConfigurationSection;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * 부모의 일부를 다른 모양으로 보여 주는 부분. 예: 숫자 3개짜리 목록을 이름이 있는 값 3개로.
 *
 * @param read  부모에서 고칠 수 있는 복사본을 만든다. 지워졌으면 null
 * @param write 고친 복사본을 부모에 적는다
 */
public record MappedNode(Node parent, UnaryOperator<ConfigurationSection> read,
                         BiConsumer<ConfigurationSection, ConfigurationSection> write) implements Node {

    @Override
    public ConfigurationSection get() {
        ConfigurationSection section = parent.get();
        return section == null ? null : read.apply(section);
    }

    @Override
    public void change(Consumer<ConfigurationSection> edit) {
        parent.change(section -> {
            ConfigurationSection copy = read.apply(section);
            if (copy == null) throw new IllegalArgumentException("그사이 지워진 항목입니다.");
            edit.accept(copy);
            write.accept(section, copy);
        });
    }
}
