package org.rpg.rpgQuest.edit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.Sections;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** 한 종류의 모든 항목. 잘못 적혀서 잠긴 항목도 고칠 수 있게 보여 준다. */
class KindMenu extends PagedMenu<String> {

    private static final int FIND_SLOT = 47;
    private static final int CREATE_SLOT = 51;

    private final Editor editor;
    private final Kind kind;
    private final Supplier<List<String>> ids;
    private final Consumer<Player> create;
    private String filter = "";

    /**
     * @param ids    보여 줄 항목
     * @param create 새로 만들기를 눌렀을 때 할 일
     */
    KindMenu(Editor editor, Kind kind, Supplier<List<String>> ids, Consumer<Player> create, Runnable back) {
        this(editor, kind, "§8" + kind.noun(), ids, create, back);
    }

    KindMenu(Editor editor, Kind kind, String title, Supplier<List<String>> ids, Consumer<Player> create, Runnable back) {
        super(editor.plugin(), title, back);
        this.editor = editor;
        this.kind = kind;
        this.ids = ids;
        this.create = create;
    }

    @Override
    protected List<String> entries(Player player) {
        return ids.get().stream().filter(id -> id.contains(filter) || editor.label(kind, id).contains(filter)).toList();
    }

    @Override
    protected ItemStack icon(Player player, String id) {
        String problem = kind.store().problems().get(id);
        List<String> lore = new ArrayList<>(List.of("§8" + id));
        if (problem != null) lore.add("§c잠김: " + problem);
        ConfigurationSection now = kind.store().raw(id);
        Material icon = kind.icon();
        if (now != null) {
            ConfigurationSection copy = Sections.copy(now);
            lore.addAll(Fields.summary(kind.fields().apply(id, copy), copy));
            Material own = Material.matchMaterial(copy.getString("icon", ""));
            if (own != null && own.isItem()) icon = own;
        }
        lore.add("§e클릭: 고치기 · Q: 지우기");
        return button(problem == null ? icon : Material.BARRIER, "§f" + editor.label(kind, id), lore);
    }

    @Override
    protected void drawExtra(Player player) {
        set(FIND_SLOT, filter.isEmpty() ? button(Material.SPYGLASS, "§f찾기", List.of("§7이름의 일부를 입력합니다."))
                : button(Material.SPYGLASS, "§f찾기: §e" + filter, List.of("§e클릭하면 모두 봅니다.")));
        set(CREATE_SLOT, button(Material.LIME_CONCRETE, "§a새로 만들기", List.of("§7보일 이름을 채팅으로 입력합니다.")));
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot == CREATE_SLOT) {
            create.accept(player);
        } else if (slot == FIND_SLOT && filter.isEmpty()) {
            ChatPrompt.ask(plugin(), player, "찾을 글자를 입력하세요.", text -> {
                filter = text;
                show(player);
            }, () -> show(player));
        } else if (slot == FIND_SLOT) {
            filter = "";
            refresh(player);
        }
    }

    @Override
    protected void onPick(Player player, String id, ClickType click) {
        Runnable back = () -> show(player);
        if (!kind.store().exists(id)) {
            refresh(player);
        } else if (Buttons.isDrop(click)) {
            new ConfirmMenu(plugin(), "§8" + kind.noun() + " 지우기", "§c" + editor.label(kind, id) + "을(를) 지울까요?", List.of("§7다른 곳에서 쓰고 있으면 지우지 않습니다."), () -> {
                Editor.guard(player, () -> editor.content().remove(kind.store(), id));
                show(player);
            }, back).open(player);
        } else {
            editor.open(player, kind, id, back);
        }
    }
}
