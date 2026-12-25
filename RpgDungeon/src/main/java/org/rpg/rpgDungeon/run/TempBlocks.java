package org.rpg.rpgDungeon.run;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.LinkedHashMap;
import java.util.Map;

/** 잠시 바꾼 블록. 방은 다음 파티가 다시 쓰므로 모두 되돌린다. */
public final class TempBlocks {

    private final Map<Block, BlockData> originals = new LinkedHashMap<>();

    public void set(Block block, Material material) {
        originals.putIfAbsent(block, block.getBlockData());
        block.setType(material, false);
    }

    public void restore() {
        originals.forEach((block, data) -> block.setBlockData(data, false));
        originals.clear();
    }
}
