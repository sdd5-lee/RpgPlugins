package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** 글자 목록에 더하고 빼는 창. */
final class TextListMenu extends PagedMenu<String> {

    private static final int HELP_SLOT = 47;
    private static final int ADD_SLOT = 51;

    private final Editing editing;
    private final Node node;
    private final String path;
    private final boolean items;

    /** @param items 바닐라 아이템 종류의 목록인지. 아래 인벤토리를 눌러 더할 수 있다 */
    TextListMenu(Editing editing, String title, Node node, String path, boolean items, Runnable back) {
        super(editing.plugin(), title, back);
        this.editing = editing;
        this.node = node;
        this.path = path;
        this.items = items;
    }

    @Override
    protected List<String> entries(Player player) {
        ConfigurationSection now = node.get();
        return now == null ? List.of() : now.getStringList(path);
    }

    @Override
    protected ItemStack icon(Player player, String text) {
        Material material = items ? Material.matchMaterial(text) : null;
        return button(material == null || !material.isItem() || material.isAir() ? Material.PAPER : material, "§f" + text, List.of("§8Q: 빼기"));
    }

    @Override
    protected void drawExtra(Player player) {
        if (items) set(HELP_SLOT, button(Material.BOOK, "§f아래 인벤토리의 아이템을 클릭하면 더합니다.", List.of("§7앞에 *를 붙이면 뒷부분만 봅니다. 예: *_SWORD")));
        set(ADD_SLOT, button(Material.LIME_CONCRETE, "§a채팅으로 더하기", List.of()));
    }

    @Override
    protected void onPick(Player player, String text, ClickType click) {
        if (click == ClickType.DROP || click == ClickType.CONTROL_DROP) change(player, all -> all.remove(text));
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot == ADD_SLOT) ChatPrompt.ask(plugin(), player, "더할 것을 입력하세요.", text -> add(player, text), () -> show(player));
    }

    @Override
    protected void onOwnClick(Player player, int slot, ClickType click) {
        ItemStack item = player.getInventory().getItem(slot);
        if (items && item != null && !item.getType().isAir()) add(player, item.getType().name());
    }

    private void add(Player player, String text) {
        change(player, all -> {
            if (all.contains(text)) throw new IllegalArgumentException("이미 있습니다: " + text);
            all.add(text);
        });
    }

    private void change(Player player, Consumer<List<String>> change) {
        SettingsMenu.guard(editing, player, () -> node.change(section -> {
            List<String> all = new ArrayList<>(section.getStringList(path));
            change.accept(all);
            section.set(path, all);
        }));
        show(player);
    }
}
