package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 순서가 있고 이름이 없는 항목의 종류.
 *
 * @param title    목록에 보일 한 줄
 * @param fields   고칠 수 있는 칸. 종류에 따라 달라질 수 있다
 * @param template 새로 만들 때 넣는 값
 */
public record ElementType(String noun, Material icon, Function<ConfigurationSection, String> title,
                          Function<ConfigurationSection, List<Field>> fields, Consumer<ConfigurationSection> template) {
}
