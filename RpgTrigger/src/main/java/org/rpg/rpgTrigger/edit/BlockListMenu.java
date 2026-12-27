package org.rpg.rpgTrigger.edit;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgCore.settings.ElementListMenu;
import org.rpg.rpgCore.settings.ElementType;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.Node;
import org.rpg.rpgTrigger.content.BlockSpot;

import java.util.List;

/** 클릭 트리거의 블록 목록. 블록을 바라보고 더한다. */
final class BlockListMenu extends ElementListMenu {

    static final String PATH = "blocks";
    private static final String YES = "확인";
    private static final int WALK_SECONDS = 300;
    private static final int REACH = 6;
    private static final int WORLD_EDGE = 30_000_000;
    private static final int HEIGHT_LIMIT = 2048;

    private static final ElementType TYPE = new ElementType("블록", Material.STONE_BUTTON,
            spot -> spot.getString("world") + " " + spot.getInt("x") + ", " + spot.getInt("y") + ", " + spot.getInt("z"),
            spot -> List.of(
                    Fields.integer("x", "x", 0, -WORLD_EDGE, WORLD_EDGE),
                    Fields.integer("y", "y", 0, -HEIGHT_LIMIT, HEIGHT_LIMIT),
                    Fields.integer("z", "z", 0, -WORLD_EDGE, WORLD_EDGE)), draft -> {
    });

    BlockListMenu(Editing editing, Node node, Runnable back) {
        super(editing, "§8누를 블록", node, PATH, TYPE, back);
    }

    @Override
    protected void add(Player player) {
        ChatPrompt.ask(plugin(), player, "블록을 바라보고 '" + YES + "'을 입력하세요.", WALK_SECONDS, text -> {
            if (text.equals(YES)) change(player, all -> all.add(lookedAt(player).toMap()));
            else show(player);
        }, () -> show(player));
    }

    /** @throws IllegalArgumentException 가까운 블록을 바라보고 있지 않으면 */
    static BlockSpot lookedAt(Player player) {
        Block block = player.getTargetBlockExact(REACH);
        if (block == null) throw new IllegalArgumentException("블록을 " + REACH + "칸 안에서 바라봐 주세요.");
        return BlockSpot.of(block);
    }
}
