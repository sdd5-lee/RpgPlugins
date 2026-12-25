package org.rpg.rpgItem.content;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Map;

/**
 * 게임에서 장비를 고칠 때 쓰는 원본 설정. 내용을 직접 바꾸지 않고 {@link Yaml#copy}로 복사해서 쓴다.
 *
 * @param equipment 장비마다 지금 쓰는 설정
 * @param effects   effects.yml의 능력마다 설정
 * @param files     equipment 폴더에 적힌 장비의 설정. 게임에서 고친 것을 버리면 이 값으로 돌아간다
 */
public record EditSource(Map<String, ConfigurationSection> equipment, Map<String, ConfigurationSection> effects,
                         Map<String, ConfigurationSection> files, EquipmentParser parser) {
}
