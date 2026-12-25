package org.rpg.rpgCore.settings;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Supplier;

/** /서버설정의 첫 창. 권한이 있는 모듈만 보인다. */
public final class HubMenu extends PagedMenu<SettingsPage> {

    private final Supplier<Collection<SettingsPage>> pages;

    public HubMenu(Plugin plugin, Supplier<Collection<SettingsPage>> pages) {
        super(plugin, "§8서버 설정", null);
        this.pages = pages;
    }

    @Override
    protected List<SettingsPage> entries(Player player) {
        return pages.get().stream().filter(page -> player.hasPermission(page.permission())).toList();
    }

    @Override
    protected ItemStack icon(Player player, SettingsPage page) {
        List<String> lore = new ArrayList<>(page.help().stream().map(line -> "§7" + line).toList());
        lore.add("§8" + page.id());
        return button(page.icon(), "§b" + page.name(), lore);
    }

    @Override
    protected void onPick(Player player, SettingsPage page, ClickType click) {
        if (player.hasPermission(page.permission())) page.opener().open(player, () -> show(player));
    }
}
