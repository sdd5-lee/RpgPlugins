package org.rpg.rpgQuest.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgQuest.RpgQuest;
import org.rpg.rpgQuest.codex.CodexService;
import org.rpg.rpgQuest.content.CodexEntry;
import org.rpg.rpgQuest.content.CodexGroup;

import java.util.ArrayList;
import java.util.List;

/** 도감 한 묶음의 항목들. */
final class CodexGroupMenu extends PagedMenu<CodexEntry> {

    private final RpgQuest quest;
    private final CodexGroup group;

    CodexGroupMenu(RpgQuest plugin, CodexGroup group, Runnable back) {
        super(plugin, "§8신화 도감: " + group.name(), back);
        this.quest = plugin;
        this.group = group;
    }

    @Override
    protected List<CodexEntry> entries(Player player) {
        return quest.content().entriesOf(group.id()).stream().filter(entry -> quest.codex().isListed(player, entry)).toList();
    }

    @Override
    protected ItemStack icon(Player player, CodexEntry entry) {
        CodexService codex = quest.codex();
        List<String> lore = new ArrayList<>();
        lore.add("§8" + entry.kind().displayName());
        boolean open = codex.isOpen(player, entry);
        if (open) entry.text().forEach(line -> lore.add("§7" + line));
        if (codex.hasClue(player, entry)) lore.add("§e단서: §f" + entry.clue());
        if (open) return button(entry.icon(), "§e" + entry.name(), lore);
        if (codex.hasClue(player, entry)) return button(Material.MAP, "§f" + entry.name(), lore);
        return button(Material.GRAY_DYE, "§8???", lore);
    }

    @Override
    protected void onPick(Player player, CodexEntry entry, ClickType click) {
    }
}
