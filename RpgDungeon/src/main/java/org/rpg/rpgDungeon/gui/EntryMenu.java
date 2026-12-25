package org.rpg.rpgDungeon.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgDungeon.RpgDungeon;
import org.rpg.rpgDungeon.content.Dungeon;

import java.util.ArrayList;
import java.util.List;

/** 던전 하나에 어떻게 들어갈지 고르는 창. */
public final class EntryMenu extends Menu {

    private static final int INFO_SLOT = 4;
    private static final int FIRST_SLOT = 19;
    private static final int GAP = 2;
    private static final int BACK_SLOT = 31;

    private record Way(boolean puzzle, boolean alone, Material icon, String name, String help) {
    }

    private final RpgDungeon plugin;
    private final Dungeon dungeon;
    private final Runnable back;
    private List<Way> ways = List.of();

    /** @param back 뒤로 버튼을 눌렀을 때 할 일. null이면 버튼이 나오지 않는다 */
    public EntryMenu(RpgDungeon plugin, Dungeon dungeon, Runnable back) {
        super(plugin, 4, dungeon.name());
        this.plugin = plugin;
        this.dungeon = dungeon;
        this.back = back;
    }

    private List<Way> findWays(Player player) {
        boolean party = dungeon.maxPlayers() > 1 && plugin.services().parties().getOnlineMembers(player).size() > 1;
        // 혼자 들어갈 수 없는 던전은 파티가 없어도 버튼을 보여 주고, 눌렀을 때 이유를 알려 준다
        boolean alone = dungeon.minPlayers() == 1 || !party;
        List<Way> result = new ArrayList<>();
        if (dungeon.hasBattle()) {
            if (alone) result.add(new Way(false, true, Material.IRON_SWORD, "§c혼자 싸우기", "싸워서 해냅니다"));
            if (party) result.add(new Way(false, false, Material.DIAMOND_SWORD, "§c파티와 함께 싸우기", "파티원 모두 함께 들어갑니다"));
        }
        if (dungeon.puzzle() != null) {
            String help = dungeon.puzzle().type().displayName() + " 퍼즐을 풉니다";
            if (alone) result.add(new Way(true, true, Material.AMETHYST_SHARD, "§b혼자 퍼즐 풀기", help));
            if (party) result.add(new Way(true, false, Material.AMETHYST_CLUSTER, "§b파티와 함께 퍼즐 풀기", help));
        }
        return result;
    }

    @Override
    protected void draw(Player player) {
        ways = findWays(player);
        set(INFO_SLOT, button(dungeon.icon(), "§f" + dungeon.name(), DungeonMenu.describe(plugin, player, dungeon)));
        for (int i = 0; i < ways.size(); i++) set(FIRST_SLOT + i * GAP, button(ways.get(i).icon(), ways.get(i).name(), List.of("§7" + ways.get(i).help())));
        if (back != null) set(BACK_SLOT, button(Material.OAK_DOOR, "§f뒤로", List.of()));
    }

    @Override
    protected void onClick(Player player, int slot, ClickType click) {
        if (slot == BACK_SLOT && back != null) {
            back.run();
            return;
        }
        for (int i = 0; i < ways.size(); i++) {
            if (slot != FIRST_SLOT + i * GAP) continue;
            Way way = ways.get(i);
            player.closeInventory();
            plugin.entrance().request(player, dungeon, way.puzzle(), way.alone(), false);
        }
    }
}
