package org.rpg.rpgCore.guide;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.ComponentBuilder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.List;
import java.util.function.Function;

/** 명령어를 골라 바로 실행하거나 채팅창에 넣는 창. */
public final class EntryMenu extends PagedMenu<AdminGuide.Entry> {

    private final Function<Player, List<AdminGuide.Entry>> source;

    /** @param back 뒤로 버튼을 눌렀을 때 할 일. null이면 버튼이 나오지 않는다 */
    public EntryMenu(Plugin plugin, String title, Function<Player, List<AdminGuide.Entry>> source, Runnable back) {
        super(plugin, "§8" + title, back);
        this.source = source;
    }

    @Override
    protected List<AdminGuide.Entry> entries(Player player) {
        return source.apply(player);
    }

    @Override
    protected ItemStack icon(Player player, AdminGuide.Entry entry) {
        return button(entry.run() ? Material.LIME_DYE : Material.PAPER, "§f" + entry.use(),
                List.of("§7" + entry.help(), "", entry.run() ? "§a클릭: 바로 실행" : "§e클릭: 채팅창에 넣기"));
    }

    @Override
    protected void onPick(Player player, AdminGuide.Entry entry, ClickType click) {
        // 창을 연 뒤에 권한을 잃었을 수 있다
        if (!entry.isAllowed(player)) {
            refresh(player);
            return;
        }
        player.closeInventory();
        if (entry.run()) player.performCommand(entry.use().substring(1));
        else suggest(player, entry);
    }

    /** 서버가 채팅창을 열어 줄 수는 없어서, 누르면 채팅창에 들어가는 글을 보낸다. */
    private static void suggest(Player player, AdminGuide.Entry entry) {
        player.spigot().sendMessage(new ComponentBuilder("[관리자] ").color(ChatColor.YELLOW)
                .append(entry.use()).color(ChatColor.WHITE)
                .append(" [눌러서 채팅창에 넣기]").color(ChatColor.GREEN)
                .event(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, entry.typed()))
                .create());
    }
}
