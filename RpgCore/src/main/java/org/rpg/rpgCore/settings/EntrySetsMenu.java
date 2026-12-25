package org.rpg.rpgCore.settings;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.PagedMenu;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 이름을 붙인 조건 묶음이나 보상 묶음의 목록. 안이 비면 묶음도 없어진다. */
final class EntrySetsMenu extends PagedMenu<String> {

    private static final int ADD_SLOT = 51;

    private final Editing editing;
    private final EntryKind kind;
    private final Node node;

    EntrySetsMenu(Editing editing, EntryKind kind, String title, Node node, Runnable back) {
        super(editing.plugin(), title, back);
        this.editing = editing;
        this.kind = kind;
        this.node = node;
    }

    @Override
    protected List<String> entries(Player player) {
        return List.copyOf(node.get().getKeys(false));
    }

    @Override
    protected ItemStack icon(Player player, String id) {
        List<String> lore = new ArrayList<>();
        for (Object raw : Sections.list(node.get(), id)) {
            if (raw instanceof Map<?, ?> map) lore.add("§7- " + kind.type(editing.core(), String.valueOf(map.get("type"))).name());
        }
        lore = new ArrayList<>(Fields.shorten(lore));
        lore.add("§e클릭: 고치기 · Q: 지우기");
        return button(kind == EntryKind.REWARD ? Material.CHEST : Material.TRIPWIRE_HOOK, "§f" + id, lore);
    }

    @Override
    protected void drawExtra(Player player) {
        set(ADD_SLOT, button(Material.LIME_CONCRETE, "§a" + kind.noun + " 묶음 만들기", List.of("§7이름을 채팅으로 입력합니다.")));
    }

    @Override
    protected void onPick(Player player, String id, ClickType click) {
        if (click != ClickType.DROP && click != ClickType.CONTROL_DROP) {
            edit(player, id);
            return;
        }
        new ConfirmMenu(plugin(), "§8" + id, "§c" + kind.noun + " 묶음 " + id + "을(를) 지울까요?", List.of(), () -> {
            SettingsMenu.guard(editing, player, () -> node.change((ConfigurationSection section) -> section.set(id, null)));
            show(player);
        }, () -> show(player)).open(player);
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot != ADD_SLOT) return;
        ChatPrompt.ask(plugin(), player, "새 묶음의 이름을 입력하세요. 띄어쓰기와 점은 쓸 수 없습니다.", id -> {
            if (SectionListMenu.ID.matcher(id).matches()) {
                edit(player, id);
            } else {
                player.sendMessage("§c[설정] 이름에는 글자, 숫자, -, _만 쓸 수 있습니다.");
                show(player);
            }
        }, () -> show(player));
    }

    private void edit(Player player, String id) {
        new EntryListMenu(editing, kind, "§8" + kind.noun + " 묶음: " + id, node, id, List.of(), () -> show(player)).open(player);
    }
}
