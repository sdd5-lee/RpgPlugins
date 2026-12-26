package org.rpg.rpgDungeon.run;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;

import java.util.LinkedHashMap;
import java.util.Map;

/** 잠시 바꾼 블록. 방은 다음 파티가 다시 쓰고, 소환한 보스는 진짜 맵에서 싸우므로 표지판의 글까지 모두 되돌린다. */
public final class TempBlocks {

    private final Map<Block, BlockState> originals = new LinkedHashMap<>();

    public void set(Block block, Material material) {
        originals.computeIfAbsent(block, Block::getState);
        block.setType(material, false);
    }

    public void restore() {
        originals.values().forEach(state -> state.update(true, false));
        originals.clear();
    }
}
