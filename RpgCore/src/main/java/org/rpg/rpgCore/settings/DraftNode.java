package org.rpg.rpgCore.settings;

import org.bukkit.configuration.ConfigurationSection;

import java.util.function.Consumer;

/** 아직 목록에 넣지 않은 새 항목. 저장하지 않는다. */
record DraftNode(ConfigurationSection get) implements Node {

    @Override
    public void change(Consumer<ConfigurationSection> edit) {
        edit.accept(get);
    }
}
