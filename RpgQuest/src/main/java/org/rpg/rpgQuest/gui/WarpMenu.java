package org.rpg.rpgQuest.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgQuest.RpgQuest;
import org.rpg.rpgQuest.content.Names;
import org.rpg.rpgQuest.content.Npc;
import org.rpg.rpgQuest.content.RpgWorld;
import org.rpg.rpgQuest.content.Warp;

import java.util.ArrayList;
import java.util.List;

/** 인물이 보내 주는 곳의 목록. 누르면 이동한다. */
public final class WarpMenu extends Menu {

    private static final int ROW = 9;

    private final RpgQuest quest;
    private final List<Warp> warps;

    public WarpMenu(RpgQuest plugin, Npc npc) {
        super(plugin, (npc.warps().size() + ROW - 1) / ROW, "§8" + Names.plain(npc.name()));
        this.quest = plugin;
        this.warps = npc.warps();
    }

    @Override
    protected void draw(Player player) {
        for (int i = 0; i < warps.size(); i++) {
            Warp warp = warps.get(i);
            RpgWorld world = quest.content().worldAt(warp.at());
            List<String> lore = new ArrayList<>();
            if (world != null) lore.add("§7" + world.name() + (world.levels().isEmpty() ? "" : " · " + world.levels() + "레벨"));
            List<String> problems = quest.story().warpProblems(player, warp);
            problems.forEach(problem -> lore.add("§c" + problem));
            if (problems.isEmpty()) lore.add("§e클릭하면 이동합니다.");
            set(i, button(problems.isEmpty() ? warp.icon() : Material.GRAY_DYE, (problems.isEmpty() ? "§f" : "§8") + warp.name(), lore));
        }
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot >= warps.size()) return;
        player.closeInventory();
        quest.portals().warp(player, warps.get(slot));
    }
}
