package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** 많은 것 중 하나를 고르는 창. */
public final class ChoiceMenu extends PagedMenu<Map.Entry<String, String>> {

    private final Map<String, String> options;
    private final Consumer<String> chosen;

    /** @param options 이름과 보여 줄 이름 */
    public ChoiceMenu(Plugin plugin, String title, Map<String, String> options, Consumer<String> chosen, Runnable back) {
        super(plugin, title, back);
        this.options = options;
        this.chosen = chosen;
    }

    @Override
    protected List<Map.Entry<String, String>> entries(Player player) {
        return List.copyOf(options.entrySet());
    }

    @Override
    protected ItemStack icon(Player player, Map.Entry<String, String> option) {
        return button(Material.PAPER, "§f" + option.getValue(), List.of("§8" + option.getKey()));
    }

    @Override
    protected void onPick(Player player, Map.Entry<String, String> option, ClickType click) {
        chosen.accept(option.getKey());
    }
}
