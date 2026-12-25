package org.rpg.rpgDungeon.room;

import org.bukkit.Chunk;
import org.bukkit.ChunkSnapshot;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.block.data.BlockData;
import org.bukkit.loot.Lootable;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgDungeon.content.Room.Layout;

import java.util.ArrayDeque;
import java.util.Deque;

/** 방의 블록을 여러 틱에 나눠 놓는다. 맵의 원본은 읽기만 한다. */
final class RoomBuilder {

    private static final int CHUNK = 16;
    /** 바이옴은 4블록마다 정해진다. */
    private static final int BIOME = 4;

    private record ChunkSpot(int x, int z) {
    }

    private final Plugin plugin;
    private final World source;
    private final World target;
    private final Layout layout;
    /** 원본에서 복사본까지의 거리. 16의 배수다. */
    private final int offsetX;
    private final int offsetZ;
    /** 원본의 청크 좌표 */
    private final Deque<ChunkSpot> chunks = new ArrayDeque<>();

    /** @param source 원본이 있는 월드. 만들어 쓰는 둥근 방이면 null */
    RoomBuilder(Plugin plugin, World source, World target, Layout layout, int offsetX, int offsetZ) {
        this.plugin = plugin;
        this.source = source;
        this.target = target;
        this.layout = layout;
        this.offsetX = offsetX;
        this.offsetZ = offsetZ;
        for (int x = layout.minX() >> 4; x <= layout.maxX() >> 4; x++) {
            for (int z = layout.minZ() >> 4; z <= layout.maxZ() >> 4; z++) chunks.add(new ChunkSpot(x, z));
        }
    }

    /** 정한 시각까지 일한다. 청크 하나는 끊지 않는다. 다 지었으면 true. */
    boolean build(long deadline) {
        while (!chunks.isEmpty()) {
            ChunkSpot spot = chunks.poll();
            // 저장하지 않는 월드라, 내려가면 지은 것이 사라진다
            target.addPluginChunkTicket(spot.x + (offsetX >> 4), spot.z + (offsetZ >> 4), plugin);
            if (source == null) buildRound(spot);
            else copy(spot);
            if (System.nanoTime() >= deadline) break;
        }
        return chunks.isEmpty();
    }

    // ==========================================
    // 맵에서 복사
    // ==========================================

    private void copy(ChunkSpot spot) {
        Chunk chunk = source.getChunkAt(spot.x, spot.z);
        ChunkSnapshot blocks = chunk.getChunkSnapshot(false, true, false);
        int fromX = Math.max(layout.minX(), spot.x * CHUNK);
        int toX = Math.min(layout.maxX(), spot.x * CHUNK + CHUNK - 1);
        int fromZ = Math.max(layout.minZ(), spot.z * CHUNK);
        int toZ = Math.min(layout.maxZ(), spot.z * CHUNK + CHUNK - 1);
        int bottom = Math.max(layout.minY(), Math.max(source.getMinHeight(), target.getMinHeight()));
        int top = Math.min(layout.maxY(), Math.min(source.getMaxHeight(), target.getMaxHeight()) - 1);
        for (int y = bottom; y <= top; y++) {
            boolean empty = blocks.isSectionEmpty((y - source.getMinHeight()) >> 4);
            for (int x = fromX; x <= toX; x++) {
                for (int z = fromZ; z <= toZ; z++) {
                    if (y % BIOME == 0 && x % BIOME == 0 && z % BIOME == 0) target.setBiome(x + offsetX, y, z + offsetZ, blocks.getBiome(x & 15, y, z & 15));
                    if (empty) continue;
                    BlockData data = blocks.getBlockData(x & 15, y, z & 15);
                    if (!data.getMaterial().isAir()) target.getBlockAt(x + offsetX, y, z + offsetZ).setBlockData(data, false);
                }
            }
        }
        for (BlockState state : chunk.getTileEntities()) {
            if (layout.contains(state.getX(), state.getY(), state.getZ())) copyContents(state);
        }
    }

    /** 표지판의 글, 머리의 모양 같은 것. 상자의 내용은 열 때마다 복제되므로 비운다. */
    private void copyContents(BlockState state) {
        BlockState copy = state.copy(target.getBlockAt(state.getX() + offsetX, state.getY(), state.getZ() + offsetZ).getLocation());
        if (copy instanceof Lootable lootable) lootable.setLootTable(null);
        if (copy instanceof Container container) container.getSnapshotInventory().clear();
        copy.update(true, false);
    }

    // ==========================================
    // 둥근 돌 방
    // ==========================================

    private void buildRound(ChunkSpot spot) {
        for (int x = Math.max(layout.minX(), spot.x * CHUNK); x <= Math.min(layout.maxX(), spot.x * CHUNK + CHUNK - 1); x++) {
            for (int z = Math.max(layout.minZ(), spot.z * CHUNK); z <= Math.min(layout.maxZ(), spot.z * CHUNK + CHUNK - 1); z++) {
                double distance = Math.sqrt(x * x + z * z);
                if (distance > layout.radius() + 1) continue;
                boolean wall = distance > layout.radius();
                for (int y = layout.minY(); y <= layout.maxY(); y++) {
                    Material material = y < layout.minY() + 1 ? Material.DEEPSLATE : wall ? Material.DEEPSLATE_BRICKS
                            : y == layout.minY() + 1 ? floor(x, z) : null;
                    if (material != null) target.getBlockAt(x + offsetX, y, z + offsetZ).setType(material, false);
                }
            }
        }
    }

    private static Material floor(int x, int z) {
        return Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0 ? Material.SEA_LANTERN : Material.POLISHED_DEEPSLATE;
    }
}
