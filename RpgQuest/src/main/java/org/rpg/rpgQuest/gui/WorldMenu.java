package org.rpg.rpgQuest.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgQuest.RpgQuest;
import org.rpg.rpgQuest.content.Faction;
import org.rpg.rpgQuest.content.RpgWorld;
import org.rpg.rpgQuest.player.Progress.Log;
import org.rpg.rpgQuest.story.StoryService;

import java.util.ArrayList;
import java.util.List;

/** 세계마다 열렸는지, 불씨를 껐는지, 완성했는지 보여 준다. */
final class WorldMenu extends PagedMenu<RpgWorld> {

    private static final int FACTION_SLOT = 47;
    private static final int EMBER_SLOT = 51;

    private final RpgQuest quest;

    WorldMenu(RpgQuest plugin, Runnable back) {
        super(plugin, "§8세계와 불씨", back);
        this.quest = plugin;
    }

    @Override
    protected List<RpgWorld> entries(Player player) {
        return List.copyOf(quest.content().worlds().all());
    }

    @Override
    protected ItemStack icon(Player player, RpgWorld world) {
        StoryService story = quest.story();
        boolean open = story.isOpen(player, world);
        List<String> lore = new ArrayList<>();
        if (!world.levels().isEmpty()) lore.add("§7" + world.levels() + "레벨");
        if (!open) {
            lore.add("§c메인 퀘스트를 진행하면 열립니다.");
            return button(Material.GRAY_DYE, "§8" + world.name(), lore);
        }
        if (world.ember()) lore.add(quest.players().get(player).has(Log.EMBERS, world.id()) ? "§a✔ 불씨를 껐습니다" : "§8○ §7불씨가 남아 있습니다");
        lore.add("");
        if (story.isComplete(player, world.id())) {
            lore.add("§a✔ 세계 완성");
        } else {
            lore.add("§f세계 완성까지");
            story.completion(player, world).forEach(check -> lore.add((check.met() ? "§a✔ " : "§8○ §7") + check.text()));
        }
        return button(world.icon(), "§d" + world.name(), lore);
    }

    @Override
    protected void onPick(Player player, RpgWorld world, ClickType click) {
    }

    @Override
    protected void drawExtra(Player player) {
        set(EMBER_SLOT, button(Material.CAMPFIRE, "§6끈 불씨 " + quest.story().countEmbers(List.of(player)) + "/" + quest.content().emberWorlds().size(), List.of()));
        Faction faction = quest.story().faction(player);
        if (faction != null) set(FACTION_SLOT, button(faction.icon(), "§f" + faction.name() + "의 편", List.of()));
    }
}
