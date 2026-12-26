package org.rpg.rpgDungeon.wand;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgDungeon.RpgDungeon;
import org.rpg.rpgDungeon.content.Boss;
import org.rpg.rpgDungeon.run.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** 완드를 우클릭하면 나오는 보스 목록. 고르면 손에 든 완드에 적는다. */
final class WandMenu extends PagedMenu<Boss> {

    private static final int REMOVE_SLOT = 50;

    private final RpgDungeon plugin;
    private final BossWand wand;

    WandMenu(RpgDungeon plugin, BossWand wand) {
        super(plugin, "소환할 보스", null);
        this.plugin = plugin;
        this.wand = wand;
    }

    @Override
    protected List<Boss> entries(Player player) {
        return plugin.content().bosses().all().stream().toList();
    }

    @Override
    protected ItemStack icon(Player player, Boss boss) {
        List<String> lore = new ArrayList<>(List.of("§7레벨 §f" + boss.level()));
        if (!boss.gates().isEmpty()) lore.add("§7기믹 §f" + boss.gates().stream().map(gate -> gate.gimmick().name()).collect(Collectors.joining(", ")));
        lore.add("");
        lore.add(boss.id().equals(wand.chosen(player.getInventory().getItemInMainHand())) ? "§a지금 고른 보스" : "§e클릭: 고르기");
        return button(boss.icon(), "§f" + boss.name(), lore);
    }

    @Override
    protected void onPick(Player player, Boss boss, ClickType click) {
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!wand.is(held)) return;
        wand.choose(held, boss);
        player.closeInventory();
        player.sendMessage(Text.BOSS_PREFIX + boss.name() + "을(를) 골랐습니다. §e소환할 땅을 보고 좌클릭하세요.");
    }

    @Override
    protected void drawExtra(Player player) {
        int alive = plugin.fields().all().size();
        if (alive > 0) set(REMOVE_SLOT, button(Material.BARRIER, "§c소환한 보스 모두 없애기", List.of("§7지금 살아 있는 보스 §f" + alive + "마리")));
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        int alive = plugin.fields().all().size();
        if (slot != REMOVE_SLOT || alive == 0) return;
        plugin.fields().closeAll();
        player.sendMessage(Text.BOSS_PREFIX + "소환한 보스 " + alive + "마리를 없앴습니다.");
        refresh(player);
    }
}
