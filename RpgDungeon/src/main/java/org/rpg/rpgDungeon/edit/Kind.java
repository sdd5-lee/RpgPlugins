package org.rpg.rpgDungeon.edit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.file.DefinitionStore;
import org.rpg.rpgCore.settings.Field;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/**
 * 창에서 만들고 고치는 항목의 종류. {@link Kinds}에 모두 있다.
 *
 * @param noun       화면에 쓸 이름. 예: 던전
 * @param fallbackId 보이는 이름으로 항목 이름을 만들 수 없을 때 쓰는 이름
 * @param fields     항목 이름과 지금 값에 따라 보여 줄 칸
 * @param fill       새로 만들 때 입력한 이름으로 넣는 값
 */
record Kind(String noun, Material icon, String help, DefinitionStore<?> store, String fallbackId,
            BiFunction<String, ConfigurationSection, List<Field>> fields, BiConsumer<ConfigurationSection, String> fill) {
}
