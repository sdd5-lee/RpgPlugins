package org.rpg.rpgDungeon.edit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.Sections;

import java.util.ArrayList;
import java.util.List;

/** 한 종류의 모든 항목. 잘못 적혀서 잠긴 항목도 고칠 수 있게 보여 준다. */
final class KindMenu extends PagedMenu<String> {

    private static final int CREATE_SLOT = 51;

    private final Editor editor;
    private final Kind kind;

    KindMenu(Editor editor, Kind kind, Runnable back) {
        super(editor.plugin(), "§8" + kind.noun(), back);
        this.editor = editor;
        this.kind = kind;
    }

    @Override
    protected List<String> entries(Player player) {
        return List.copyOf(kind.store().ids());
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
        set(CREATE_SLOT, button(Material.LIME_CONCRETE, "§a새로 만들기", List.of("§7보일 이름을 채팅으로 입력합니다.")));
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot == CREATE_SLOT) editor.create(player, kind, () -> show(player));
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
