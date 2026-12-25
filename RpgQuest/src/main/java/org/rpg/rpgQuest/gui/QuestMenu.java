package org.rpg.rpgQuest.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgQuest.RpgQuest;
import org.rpg.rpgQuest.content.Quest;
import org.rpg.rpgQuest.quest.QuestService;

import java.util.ArrayList;
import java.util.List;

/** /퀘스트 */
public final class QuestMenu extends PagedMenu<Quest> {

    private enum Tab {
        ACTIVE(46, "진행 중", Material.WRITABLE_BOOK),
        OPEN(47, "받을 수 있음", Material.BOOK),
        DONE(48, "끝냄", Material.BOOKSHELF);

        private final int slot;
        private final String title;
        private final Material icon;

        Tab(int slot, String title, Material icon) {
            this.slot = slot;
            this.title = title;
            this.icon = icon;
        }
    }

    private static final int CODEX_SLOT = 50;
    private static final int WORLDS_SLOT = 51;

    private final RpgQuest quest;
    private final QuestService quests;
    private Tab tab = Tab.ACTIVE;

    public QuestMenu(RpgQuest plugin) {
        super(plugin, "§8퀘스트", null);
        this.quest = plugin;
        this.quests = plugin.quests();
    }

    @Override
    protected List<Quest> entries(Player player) {
        return entries(player, tab);
    }

    private List<Quest> entries(Player player, Tab which) {
        return switch (which) {
            case ACTIVE -> quests.active(player);
            case OPEN -> quests.open(player).stream().filter(entry -> !entry.auto()).toList();
            case DONE -> quests.done(player);
        };
    }

    @Override
    protected ItemStack icon(Player player, Quest entry) {
        List<String> lore = new ArrayList<>();
        lore.add("§8" + entry.kind().displayName() + " 퀘스트 · " + entry.level() + "레벨부터");
        entry.description().forEach(line -> lore.add("§7" + line));
        if (tab == Tab.ACTIVE) {
            lore.add("");
            entry.objectives().forEach(objective -> lore.add("§7- " + quests.goalText(player, entry, objective)));
        } else if (tab == Tab.OPEN) {
            lore.add("");
            entry.objectives().forEach(objective -> lore.add("§7- §f" + quest.content().names().objective(objective)
                    + (objective.amount() > 1 ? " " + objective.amount() : "")));
        }
        if (tab != Tab.DONE && !entry.rewardTexts().isEmpty() && !quest.core().hasClaimed(player, entry.claimSource())) {
            lore.add("");
            entry.rewardTexts().forEach(text -> lore.add("§6+ §f" + text));
        }
        if (tab != Tab.DONE) lore.add("");
        Material icon = Material.BOOK;
        switch (tab) {
            case ACTIVE -> {
                boolean ready = quests.isReady(player, entry);
                icon = ready ? Material.ENCHANTED_BOOK : Material.WRITABLE_BOOK;
                if (ready) lore.add(entry.finish() == Quest.Finish.MENU ? "§a클릭하여 완료" : "§a" + quests.howToFinish(entry));
                if (entry.kind() != Quest.Kind.MAIN) lore.add("§8쉬프트 + 오른쪽 클릭: 포기");
            }
            case OPEN -> {
                if (!quests.hasLevel(player, entry)) {
                    icon = Material.GRAY_DYE;
                    lore.add("§c" + entry.level() + "레벨이 되면 받을 수 있습니다.");
                } else {
                    lore.add(entry.giver() == null ? "§a클릭하여 받기" : "§e" + quest.content().names().npc(entry.giver()) + "§f에게 말을 걸어 받기");
                }
            }
            case DONE -> icon = Material.PAPER;
        }
        return button(icon, entry.kind().color() + entry.name(), lore);
    }

    @Override
    protected void onPick(Player player, Quest entry, ClickType click) {
        if (tab == Tab.ACTIVE && click == ClickType.SHIFT_RIGHT && entry.kind() != Quest.Kind.MAIN) {
            new ConfirmMenu(quest, "§8퀘스트 포기", "§f" + entry.name() + "을(를) 포기할까요?", List.of("§7지금까지 센 수가 사라집니다."),
                    () -> quests.abandon(player, entry), () -> open(player)).open(player);
        } else if (tab == Tab.ACTIVE && click == ClickType.LEFT && entry.finish() == Quest.Finish.MENU) {
            if (quests.finish(player, entry)) refresh(player);
        } else if (tab == Tab.OPEN && entry.giver() == null && quests.start(player, entry)) {
            switchTo(player, Tab.ACTIVE);
        }
    }

    private void switchTo(Player player, Tab next) {
        tab = next;
        refresh(player);
    }

    @Override
    protected void drawExtra(Player player) {
        for (Tab each : Tab.values()) {
            set(each.slot, button(each.icon, (each == tab ? "§a" : "§f") + each.title + " §7" + entries(player, each).size(), List.of()));
        }
        set(CODEX_SLOT, button(Material.KNOWLEDGE_BOOK, "§b신화 도감", List.of()));
        set(WORLDS_SLOT, button(Material.ENDER_EYE, "§d세계와 불씨", List.of()));
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        for (Tab each : Tab.values()) {
            if (each.slot == slot) switchTo(player, each);
        }
        if (slot == CODEX_SLOT) new CodexMenu(quest).open(player);
        if (slot == WORLDS_SLOT) new WorldMenu(quest, () -> open(player)).open(player);
    }
}
