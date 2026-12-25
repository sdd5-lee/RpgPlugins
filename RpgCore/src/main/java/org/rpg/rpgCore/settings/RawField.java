package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.Menu;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** 설정 파일에 적는 모양 그대로 채팅으로 입력하는 칸. */
final class RawField extends Field {

    private static final String TYPE = "type";

    @Override
    protected ItemStack icon(ConfigurationSection now) {
        String text = describe(now);
        return Menu.button(Material.WRITABLE_BOOK, "§f직접 적기", List.of(text == null ? "§7아직 비어 있습니다." : text,
                "§7설정 파일에 적는 모양 그대로 입력합니다.", "§7예: item: minecraft:bread, amount: 5", "§8클릭: 채팅으로 입력"));
    }

    @Override
    protected String describe(ConfigurationSection now) {
        Map<String, Object> values = Sections.toMap(now);
        values.remove(TYPE);
        return values.isEmpty() ? null : "§f" + values.entrySet().stream().map(entry -> entry.getKey() + ": " + entry.getValue()).collect(Collectors.joining(", "));
    }

    @Override
    protected void click(SettingsMenu menu, Player player, ClickType click) {
        menu.ask(player, "값을 '이름: 값, 이름: 값' 모양으로 입력하세요.", text -> {
            ConfigurationSection typed = parse(text);
            menu.node().change(section -> {
                for (String key : section.getKeys(false)) if (!key.equals(TYPE)) section.set(key, null);
                for (String key : typed.getKeys(false)) if (!key.equals(TYPE)) section.set(key, typed.get(key));
            });
        });
    }

    private static ConfigurationSection parse(String text) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString("v: {" + text + "}");
        } catch (InvalidConfigurationException e) {
            throw new IllegalArgumentException("모양이 잘못되었습니다. 예: item: minecraft:bread, amount: 5");
        }
        return Sections.copy(yaml.getConfigurationSection("v"));
    }
}
