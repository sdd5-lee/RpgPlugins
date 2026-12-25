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
    private final Kind kind;

    /** 무엇의 목록인지. 아이템은 아래 인벤토리를 눌러 더할 수 있다. */
    enum Kind {
        TEXT,
        /** 바닐라 아이템 종류. 예: DIAMOND_SWORD, *_SWORD */
        MATERIAL,
        /** RpgCore의 아이템 이름. 예: rpgitem:uruz_1 */
        ITEM
    }

    TextListMenu(Editing editing, String title, Node node, String path, Kind kind, Runnable back) {
        super(editing.plugin(), title, back);
        this.editing = editing;
        this.node = node;
        this.path = path;
        this.kind = kind;
    }

    @Override
    protected List<String> entries(Player player) {
        ConfigurationSection now = node.get();
        return now == null ? List.of() : now.getStringList(path);
    }

    @Override
    protected ItemStack icon(Player player, String text) {
        return button(material(text), "§f" + text, List.of("§8Q: 빼기"));
    }

    private Material material(String text) {
        Material material = kind == Kind.TEXT ? null : Material.matchMaterial(text);
        if (material != null && material.isItem() && !material.isAir()) return material;
        return kind == Kind.ITEM ? Material.CHEST : Material.PAPER;
    }

    @Override
    protected void drawExtra(Player player) {
        if (kind != Kind.TEXT) {
            set(HELP_SLOT, button(Material.BOOK, "§f아래 인벤토리의 아이템을 클릭하면 더합니다.",
                    kind == Kind.MATERIAL ? List.of("§7앞에 *를 붙이면 뒷부분만 봅니다. 예: *_SWORD") : List.of("§7아이템은 사라지지 않습니다.")));
        }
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
        if (kind == Kind.TEXT || item == null || item.getType().isAir()) return;
        if (kind == Kind.MATERIAL) {
            add(player, item.getType().name());
            return;
        }
        ItemStack copy = item.clone();
        editing.run(player, () -> add(player, Fields.itemId(editing.core(), copy)));
    }

    private void add(Player player, String text) {
        change(player, all -> {
            if (kind == Kind.ITEM) editing.core().createItems(text, 1); // 없는 아이템이면 여기서 거절한다
            if (all.contains(text)) throw new IllegalArgumentException("이미 있습니다: " + text);
            all.add(text);
        });
    }

    private void change(Player player, Consumer<List<String>> change) {
        editing.run(player, () -> node.change(section -> {
            List<String> all = new ArrayList<>(section.getStringList(path));
            change.accept(all);
            section.set(path, all);
        }));
        show(player);
    }
}
