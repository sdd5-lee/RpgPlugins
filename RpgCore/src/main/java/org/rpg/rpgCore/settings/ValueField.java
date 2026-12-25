package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.Menu;

import java.util.ArrayList;
import java.util.List;

/** 이름과 값이 있는 칸. */
abstract class ValueField extends Field {

    static final String STEP_HELP = "§8왼쪽 + · 오른쪽 - · 쉬프트 10배";
    static final String TYPE_HELP = "§8Q: 직접 입력 · F: 기본값으로";
    static final String CLICK_HELP = "§8클릭: 바꾸기";

    final String path;
    final String name;
    final List<String> help;

    ValueField(String path, String name, String... help) {
        this.path = path;
        this.name = name;
        this.help = List.of(help);
    }

    abstract String value(ConfigurationSection now);

    abstract Material material(ConfigurationSection now);

    /** 누르는 방법. */
    abstract List<String> controls();

    /** 설명 위에 보여 줄 값. 값이 길 때 쓴다. */
    List<String> details(ConfigurationSection now) {
        return List.of();
    }

    @Override
    protected final ItemStack icon(ConfigurationSection now) {
        List<String> lore = new ArrayList<>(details(now));
        help.forEach(line -> lore.add("§7" + line));
        lore.addAll(controls());
        return Menu.button(material(now), "§f" + name + ": §e" + value(now), lore);
    }

    @Override
    protected String describe(ConfigurationSection now) {
        return "§7" + name + ": §f" + value(now);
    }
}
