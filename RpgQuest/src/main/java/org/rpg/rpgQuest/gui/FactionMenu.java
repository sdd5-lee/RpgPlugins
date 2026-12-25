package org.rpg.rpgQuest.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.rpg.rpgCore.menu.ConfirmMenu;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgQuest.RpgQuest;
import org.rpg.rpgQuest.content.Faction;

import java.util.List;

/** 한 편이 될 종족을 고르는 창. 한 번만 고를 수 있어서 한 번 더 묻는다. */
public final class FactionMenu extends Menu {

    private static final int[] SLOTS = {10, 12, 14, 16, 11, 13, 15, 9, 17};

    private final RpgQuest quest;
    private List<Faction> shown = List.of();

    public FactionMenu(RpgQuest plugin) {
        super(plugin, 3, "§8종족 고르기");
        this.quest = plugin;
    }

    @Override
    protected void draw(Player player) {
        shown = quest.content().factions().all().stream().limit(SLOTS.length).toList();
        for (int i = 0; i < shown.size(); i++) {
            Faction faction = shown.get(i);
            set(SLOTS[i], button(faction.icon(), "§e" + faction.name(), faction.description().stream().map(line -> "§7" + line).toList()));
        }
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        for (int i = 0; i < shown.size(); i++) {
            if (SLOTS[i] != slot) continue;
            Faction faction = shown.get(i);
            if (quest.story().faction(player) != null) {
                player.closeInventory();
                quest.core().sendNotice(player, "§c[세계] 이미 종족을 골랐습니다.");
                return;
            }
            new ConfirmMenu(quest, "§8종족 고르기", "§f" + faction.name() + "의 편이 될까요?",
                    List.of("§c한 번 고르면 바꿀 수 없습니다.", "§7시간이 되돌아갔을 때만 다시 고릅니다.", "§7이 종족과는 서로 싸울 수 없습니다."),
                    () -> quest.story().chooseFaction(player, faction), () -> open(player)).open(player);
        }
    }
}
