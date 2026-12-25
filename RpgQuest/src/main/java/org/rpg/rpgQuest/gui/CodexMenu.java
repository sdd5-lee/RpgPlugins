package org.rpg.rpgQuest.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgQuest.RpgQuest;
import org.rpg.rpgQuest.codex.CodexService;
import org.rpg.rpgQuest.content.CodexGroup;
import org.rpg.rpgQuest.content.Stage;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** 도감의 묶음을 고르는 창. */
public final class CodexMenu extends Menu {

    private static final int TOTAL_SLOT = 49;
    private static final int GROUP_SLOTS = 45;

    private final RpgQuest quest;
    private List<CodexGroup> shown = List.of();

    public CodexMenu(RpgQuest plugin) {
        super(plugin, 6, "§8신화 도감");
        this.quest = plugin;
    }

    @Override
    protected void draw(Player player) {
        CodexService codex = quest.codex();
        shown = quest.content().groups().all().stream().limit(GROUP_SLOTS).toList();
        for (int i = 0; i < shown.size(); i++) {
            CodexGroup group = shown.get(i);
            CodexService.Fill fill = codex.fill(player, group);
            List<String> lore = new ArrayList<>(List.of("§7" + fill.opened() + "/" + fill.total() + " §8(" + fill.percent() + "%)"));
            addStages(lore, group.stages(), stage -> codex.hasReward(player, group, stage));
            set(i, button(group.icon(), "§e" + group.name(), lore));
        }
        CodexService.Fill all = codex.fillAll(player);
        List<String> lore = new ArrayList<>(List.of("§7" + all.opened() + "/" + all.total() + " §8(" + all.percent() + "%)"));
        addStages(lore, quest.content().settings().codexStages(), stage -> codex.hasReward(player, stage));
        set(TOTAL_SLOT, button(Material.KNOWLEDGE_BOOK, "§b모든 도감", lore));
    }

    private static void addStages(List<String> lore, List<Stage> stages, Predicate<Stage> claimed) {
        for (Stage stage : stages) {
            lore.add((claimed.test(stage) ? "§a✔ " : "§8○ §7") + stage.percent() + "%: " + String.join(", ", stage.rewardTexts()));
        }
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot < shown.size()) new CodexGroupMenu(quest, shown.get(slot), () -> open(player)).open(player);
    }
}
