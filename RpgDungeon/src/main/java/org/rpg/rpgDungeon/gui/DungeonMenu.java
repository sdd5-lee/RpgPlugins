package org.rpg.rpgDungeon.gui;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.api.Condition;
import org.rpg.rpgCore.menu.PagedMenu;
import org.rpg.rpgDungeon.RpgDungeon;
import org.rpg.rpgDungeon.content.Dungeon;
import org.rpg.rpgDungeon.run.Run;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** /던전. 던전을 고르거나 나간다. */
public final class DungeonMenu extends PagedMenu<Dungeon> {

    private static final int FOLLOW_SLOT = 47;
    private static final int COUNT_SLOT = 48;
    private static final int LEAVE_SLOT = 50;

    private final RpgDungeon plugin;

    public DungeonMenu(RpgDungeon plugin) {
        super(plugin, "던전", null);
        this.plugin = plugin;
    }

    @Override
    protected List<Dungeon> entries(Player player) {
        boolean admin = player.hasPermission("rpgdungeon.admin");
        return plugin.content().dungeons().all().stream().filter(dungeon -> admin || dungeon.problem(plugin.content()) == null)
                .sorted(Comparator.comparing(Dungeon::kind)).toList();
    }

    @Override
    protected ItemStack icon(Player player, Dungeon dungeon) {
        List<String> lore = new ArrayList<>(describe(plugin, player, dungeon));
        lore.add("");
        String problem = dungeon.problem(plugin.content());
        lore.add(problem == null ? "§e클릭: 들어가기" : "§c준비 중: " + problem);
        return button(dungeon.icon(), "§f" + dungeon.name(), lore);
    }

    static List<String> describe(RpgDungeon plugin, Player player, Dungeon dungeon) {
        List<String> lore = new ArrayList<>();
        lore.add("§8" + dungeon.kind().displayName());
        dungeon.description().forEach(line -> lore.add("§7" + line));
        if (!dungeon.levels().isEmpty()) lore.add("§7권장 레벨 §f" + dungeon.levels());
        lore.add("§7인원 §f" + (dungeon.minPlayers() == dungeon.maxPlayers() ? dungeon.minPlayers() : dungeon.minPlayers() + "~" + dungeon.maxPlayers()) + "명");
        if (dungeon.gate() != null) lore.add("§7입구 §f" + dungeon.gate().describe() + " §7근처에 모두 모여야 합니다");
        for (Condition condition : dungeon.conditions().conditions()) {
            lore.add((condition.test(player) ? "§a✔ " : "§c✘ ") + "§7" + condition.describe(player));
        }
        if (dungeon.kind() == Dungeon.Kind.BOSS && dungeon.boss() != null) {
            lore.add("§7오늘 남은 보상 §f" + plugin.daily().left(player, dungeon.boss()) + "번");
        } else if (dungeon.kind() == Dungeon.Kind.EMBER && plugin.services().quests().getEmbers(player).contains(dungeon.world())) {
            lore.add("§b불씨를 이미 껐습니다");
        } else if (dungeon.record() != null && plugin.core().hasClaimed(player, dungeon.record())) {
            lore.add("§a이미 통과했습니다");
        }
        return lore;
    }

    @Override
    protected void drawExtra(Player player) {
        set(COUNT_SLOT, button(Material.CLOCK, "§f열린 던전 " + plugin.runs().all().size() + "/" + plugin.content().settings().maxOpen(), List.of("§7가득 차면 순서를 기다립니다")));
        Run follow = plugin.entrance().findFollowable(player);
        if (follow != null) set(FOLLOW_SLOT, button(Material.ENDER_EYE, "§d파티가 있는 던전으로", List.of("§7" + follow.dungeon().name(), "§7" + follow.state().displayName())));
        if (plugin.runs().of(player) != null) set(LEAVE_SLOT, button(Material.BARRIER, "§c던전 나가기", List.of("§7들어온 자리로 돌아갑니다", "§7파티장이 나가면 모두 함께 나갑니다")));
        else if (plugin.entrance().isWaiting(player)) set(LEAVE_SLOT, button(Material.BARRIER, "§c입장 취소", List.of("§7함께 가는 파티 모두 취소됩니다")));
    }

    @Override
    protected void onExtra(Player player, int slot, ClickType click) {
        if (slot == FOLLOW_SLOT && plugin.entrance().findFollowable(player) != null) {
            player.closeInventory();
            plugin.entrance().follow(player);
        } else if (slot == LEAVE_SLOT) {
            player.closeInventory();
            if (plugin.runs().of(player) != null) plugin.runs().leave(player);
            else plugin.entrance().cancel(player);
        }
    }

    @Override
    protected void onPick(Player player, Dungeon dungeon, ClickType click) {
        new EntryMenu(plugin, dungeon, () -> show(player)).open(player);
    }
}
