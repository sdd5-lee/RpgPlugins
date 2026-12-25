package org.rpg.rpgCore.settings;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 이름을 붙여 여러 개 넣는 항목의 종류.
 *
 * @param noun     화면에 쓸 이름. 예: 효과
 * @param icon     목록에 보일 모습
 * @param fields   고칠 수 있는 칸
 * @param template 새로 만들 때 넣는 값. null이면 게임 안에서 더하거나 뺄 수 없다
 * @param warning  지우기 전에 보여 줄 설명
 * @param check    새로 만들 때 이름을 더 검사한다. 쓸 수 없으면 {@link IllegalArgumentException}
 */
public record SectionType(String noun, BiFunction<String, ConfigurationSection, ItemStack> icon,
                          Function<ConfigurationSection, List<Field>> fields, Consumer<ConfigurationSection> template,
                          List<String> warning, Consumer<String> check) {

    public SectionType(String noun, BiFunction<String, ConfigurationSection, ItemStack> icon, List<Field> fields,
                       Consumer<ConfigurationSection> template, String... warning) {
        this(noun, icon, now -> fields, template, List.of(warning));
    }

    public SectionType(String noun, BiFunction<String, ConfigurationSection, ItemStack> icon,
                       Function<ConfigurationSection, List<Field>> fields, Consumer<ConfigurationSection> template, List<String> warning) {
        this(noun, icon, fields, template, warning, id -> { });
    }

    /** 새로 만드는 이름에 규칙을 더한다. */
    public SectionType checking(Consumer<String> check) {
        return new SectionType(noun, icon, fields, template, warning, check);
    }
}
