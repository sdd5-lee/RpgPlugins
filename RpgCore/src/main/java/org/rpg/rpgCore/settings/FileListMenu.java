package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** 같은 종류의 항목을 여러 파일에 나누어 적는 폴더에서 파일을 고르는 창. */
public final class FileListMenu extends PagedMenu<String> {

    private final Editing editing;
    private final Supplier<? extends Map<String, ? extends Node>> files;
    private final Supplier<SectionType> type;

    /** @param files 파일 이름과 내용 */
    public FileListMenu(Editing editing, String title, Supplier<? extends Map<String, ? extends Node>> files, Supplier<SectionType> type, Runnable back) {
        super(editing.plugin(), title, back);
        this.editing = editing;
        this.files = files;
        this.type = type;
    }

    @Override
    protected List<String> entries(Player player) {
        return List.copyOf(files.get().keySet());
    }

    @Override
    protected ItemStack icon(Player player, String file) {
        ConfigurationSection content = files.get().get(file).get();
        List<String> names = content.getKeys(false).stream().map(id -> "§8- §f" + content.getString(id + ".name", id)).toList();
        return Icons.with(button(Material.BOOKSHELF, "§b" + file, Fields.shorten(names)), "§7" + type.get().noun() + " " + names.size() + "개", "§e클릭하면 엽니다.");
    }

    @Override
    protected void onPick(Player player, String file, ClickType click) {
        Node content = files.get().get(file);
        if (content == null) refresh(player);
        else new SectionListMenu(editing, "§8" + file, content, type.get(), () -> show(player)).open(player);
    }
}
