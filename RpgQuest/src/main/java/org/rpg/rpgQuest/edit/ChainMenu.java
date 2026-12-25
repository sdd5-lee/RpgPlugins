package org.rpg.rpgQuest.edit;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.ChoiceMenu;
import org.rpg.rpgQuest.content.Content;
import org.rpg.rpgQuest.content.Quest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** 퀘스트 하나의 앞과 뒤를 보고 잇는 창. 앞뒤의 퀘스트를 누르면 그 퀘스트가 가운데로 온다. */
final class ChainMenu extends Menu {

    private static final int BEFORE_LABEL = 0;
    private static final int BEFORE_START = 1;
    private static final int CENTER = 22;
    private static final int NEXT_LABEL = 36;
    private static final int NEXT_START = 37;
    private static final int ROW = 8;
    private static final int LINK_BEFORE = 46;
    private static final int BACK = 49;
    private static final int LINK_NEXT = 51;
    private static final int CREATE_NEXT = 52;

    private final Editor editor;
    private final Content content;
    private final Runnable back;
    private String quest;
    private List<String> before = List.of();
    private List<String> next = List.of();

    ChainMenu(Editor editor, String quest, Runnable back) {
        super(editor.plugin(), 6, "§8이어지는 퀘스트");
        this.editor = editor;
        this.content = editor.content();
        this.quest = quest;
        this.back = back;
    }

    @Override
    protected void draw(Player player) {
        before = content.after(quest).stream().limit(ROW).toList();
        next = content.nextIds(quest).stream().limit(ROW).toList();
        set(BEFORE_LABEL, button(Material.OAK_SIGN, "§f앞 퀘스트", List.of("§7모두 끝내야 가운데 퀘스트를 받을 수 있습니다.")));
        for (int i = 0; i < before.size(); i++) set(BEFORE_START + i, neighbor(before.get(i)));
        set(CENTER, icon(quest, "§e클릭: 이 퀘스트 고치기"));
        set(NEXT_LABEL, button(Material.OAK_SIGN, "§f다음 퀘스트", List.of("§7가운데 퀘스트를 끝내면 받을 수 있습니다.", "§7여러 개를 이으면 갈라집니다.")));
        for (int i = 0; i < next.size(); i++) set(NEXT_START + i, neighbor(next.get(i)));
        set(LINK_BEFORE, button(Material.LEAD, "§f있는 퀘스트를 앞에 잇기", List.of()));
        set(BACK, button(Material.OAK_DOOR, "§f뒤로", List.of()));
        set(LINK_NEXT, button(Material.LEAD, "§f있는 퀘스트를 다음에 잇기", List.of()));
        set(CREATE_NEXT, button(Material.LIME_CONCRETE, "§a다음 퀘스트 만들기", Editor.NEXT_HELP));
    }

    private ItemStack neighbor(String id) {
        return icon(id, "§e클릭: 가운데로 · Q: 끊기");
    }

    private ItemStack icon(String id, String help) {
        Quest found = content.quests().get(id);
        List<String> lore = new ArrayList<>(List.of("§8" + id));
        if (found == null) {
            lore.add("§c잠김: " + content.quests().problems().getOrDefault(id, "지워진 퀘스트"));
        } else {
            lore.add("§7" + found.kind().displayName() + " · " + found.level() + "레벨부터 · " + editor.giverOf(found));
            found.objectives().forEach(objective -> lore.add("§7- " + content.names().objective(objective)
                    + (objective.amount() > 1 ? " " + objective.amount() : "")));
        }
        lore.add(help);
        return button(found == null ? Material.BARRIER : Material.WRITABLE_BOOK, (found == null ? "§f" : found.kind().color()) + content.names().quest(id), lore);
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        Runnable here = () -> open(player);
        int previousIndex = slot - BEFORE_START;
        int nextIndex = slot - NEXT_START;
        if (previousIndex >= 0 && previousIndex < before.size()) {
            pick(player, before.get(previousIndex), click, before.get(previousIndex), quest);
        } else if (nextIndex >= 0 && nextIndex < next.size()) {
            pick(player, next.get(nextIndex), click, quest, next.get(nextIndex));
        } else if (slot == CENTER && content.quests().exists(quest)) {
            editor.openQuest(player, quest, here);
        } else if (slot == LINK_BEFORE) {
            choose(player, "앞에 이을 퀘스트", content.canPrecede(quest), id -> content.link(id, quest));
        } else if (slot == LINK_NEXT) {
            choose(player, "다음에 이을 퀘스트", content.canFollow(quest), id -> content.link(quest, id));
        } else if (slot == CREATE_NEXT) {
            editor.createQuest(player, quest, null, here);
        } else if (slot == BACK) {
            back.run();
        }
    }

    private void pick(Player player, String id, ClickType click, String from, String to) {
        if (Buttons.isDrop(click)) Editor.guard(player, () -> content.unlink(from, to));
        else quest = id;
        refresh(player);
    }

    private void choose(Player player, String title, List<String> ids, Consumer<String> link) {
        new ChoiceMenu(plugin(), "§8" + title, editor.labels(ids, content.names()::quest), id -> {
            Editor.guard(player, () -> link.accept(id));
            open(player);
        }, () -> open(player)).open(player);
    }
}
