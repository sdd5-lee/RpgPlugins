package org.rpg.rpgHud.menu;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgHud.HudSettings.Shortcut;
import org.rpg.rpgHud.pack.Pictures;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 유저가 자주 쓰는 기능을 모아 둔 창. 버튼마다 유저의 명령어를 대신 쳐 준다. */
public final class HudMenu extends Menu {

    /** 이보다 많으면 버튼을 띄우지 않고 붙여서 놓는다. */
    private static final int WIDE_LIMIT = 12;
    private static final int WIDE_COLUMNS = 4;
    private static final int COLUMNS = 7;

    private final List<Shortcut> shortcuts;
    private final boolean pack;
    private final Map<Integer, Shortcut> buttons = new HashMap<>();

    /** @param pack 리소스팩의 그림으로 보여 줄 수 있는 유저인지 */
    public HudMenu(Plugin plugin, List<Shortcut> shortcuts, boolean pack) {
        super(plugin, shortcuts.size() <= WIDE_LIMIT ? 5 : 6, "§8편의 메뉴");
        this.shortcuts = shortcuts;
        this.pack = pack;
    }

    @Override
    protected void draw(Player player) {
        buttons.clear();
        List<Shortcut> usable = shortcuts.stream().filter(shortcut -> isUsable(player, shortcut)).toList();
        for (int i = 0; i < usable.size(); i++) {
            int slot = slot(i, usable.size());
            buttons.put(slot, usable.get(i));
            set(slot, icon(usable.get(i)));
        }
    }

    private static int slot(int index, int count) {
        if (count <= WIDE_LIMIT) return (index / WIDE_COLUMNS + 1) * 9 + 1 + index % WIDE_COLUMNS * 2;
        return (index / COLUMNS + 1) * 9 + 1 + index % COLUMNS;
    }

    /** 그 명령어의 플러그인이 없거나 권한이 없으면 버튼을 보여 주지 않는다. */
    private static boolean isUsable(Player player, Shortcut shortcut) {
        PluginCommand command = Bukkit.getPluginCommand(shortcut.command().split(" ", 2)[0]);
        return command != null && command.getPlugin().isEnabled() && command.testPermissionSilent(player);
    }

    private ItemStack icon(Shortcut shortcut) {
        List<String> lore = new ArrayList<>();
        shortcut.lore().forEach(line -> lore.add("§7" + line));
        lore.add("");
        lore.add("§e클릭: 열기 §8(/" + shortcut.command() + ")");
        ItemStack item = button(shortcut.material(), "§f§l" + shortcut.name(), lore);
        ItemMeta meta = item.getItemMeta();
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        if (pack && Pictures.MENU_ICONS.contains(shortcut.icon())) meta.setItemModel(new NamespacedKey("rpghud", "menu/" + shortcut.icon()));
        item.setItemMeta(meta);
        return item;
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        Shortcut shortcut = buttons.get(slot);
        if (shortcut == null) return;
        player.closeInventory(); // 글로만 답하는 명령어도 있다
        run(player, shortcut.command());
    }

    /** 보스전 중 이동 금지처럼 직접 입력한 명령어에 거는 제한을 버튼으로 피하지 못하게, 입력했을 때와 같은 이벤트를 먼저 부른다. */
    private static void run(Player player, String command) {
        PlayerCommandPreprocessEvent event = new PlayerCommandPreprocessEvent(player, "/" + command);
        Bukkit.getPluginManager().callEvent(event);
        if (!event.isCancelled()) Bukkit.dispatchCommand(event.getPlayer(), event.getMessage().substring(1));
    }
}
