package org.rpg.rpgCore.settings;

import org.bukkit.configuration.ConfigurationSection;

import java.util.function.Consumer;

/** 설정의 한 부분. 창은 이것으로 값을 보고 바꾼다. */
public interface Node {

    /** 지금 값. 읽기만 한다. 그사이 지워졌으면 null. */
    ConfigurationSection get();

    /**
     * 값을 바꾸고 바로 저장하고 적용한다.
     *
     * @throws IllegalArgumentException 바꾼 값이 규칙에 맞지 않으면. 이때는 아무것도 바뀌지 않는다
     */
    void change(Consumer<ConfigurationSection> edit);

    /** 아래에 있는 묶음. 적혀 있지 않으면 비어 있는 것으로 보고, 값을 넣으면 만든다. */
    default Node child(String path) {
        return new MappedNode(this, parent -> Sections.copy(parent.getConfigurationSection(path)),
                (parent, child) -> Sections.replace(parent, path, child.getKeys(false).isEmpty() ? null : child));
    }

    /** 목록의 한 칸. 그사이 순서가 바뀌거나 지워졌으면 {@link #get}이 null이다. */
    default Node element(String list, int index) {
        return new ElementNode(this, list, index, Sections.list(get(), list).get(index));
    }

    /** 이름을 붙여 여러 개 넣는 항목 하나. 지워졌으면 {@link #get}이 null이다. */
    default Node entry(String id) {
        return new MappedNode(this, parent -> parent.isConfigurationSection(id) ? Sections.copy(parent.getConfigurationSection(id)) : null,
                (parent, child) -> Sections.replace(parent, id, child));
    }
}
