package org.rpg.rpgDungeon.edit;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.file.DefinitionStore;
import org.rpg.rpgCore.settings.Node;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgDungeon.content.Content;

import java.util.function.Consumer;

/** 설정 파일의 항목 하나. */
record StoreNode(Content content, DefinitionStore<?> store, String id) implements Node {

    @Override
    public ConfigurationSection get() {
        return store.exists(id) && store.raw(id) != null ? Sections.copy(store.raw(id)) : null;
    }

    @Override
    public void change(Consumer<ConfigurationSection> edit) {
        content.edit(store, id, edit);
    }
}
