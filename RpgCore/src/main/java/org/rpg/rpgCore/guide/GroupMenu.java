package org.rpg.rpgCore.guide;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.List;

/** /관리자의 첫 창. 명령어의 묶음을 고른다. */
public final class GroupMenu extends PagedMenu<AdminGuide.Group> {

    private final AdminGuide guide;

    public GroupMenu(Plugin plugin, AdminGuide guide) {
        super(plugin, "§8관리자 명령어", null);
        this.guide = guide;
    }

    @Override
    protected List<AdminGuide.Group> entries(Player player) {
        return guide.visibleTo(player);
    }

    @Override
    protected ItemStack icon(Player player, AdminGuide.Group group) {
        return button(group.icon(), "§b" + group.name(), List.of("§7명령어 " + group.visibleTo(player).size() + "개"));
    }

    @Override
    protected void onPick(Player player, AdminGuide.Group group, ClickType click) {
        new EntryMenu(plugin(), group.name(), group::visibleTo, () -> show(player)).open(player);
    }
}
