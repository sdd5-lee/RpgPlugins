package org.rpg.rpgDungeon.room;

import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgDungeon.content.Room;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 던전 월드와 그 안의 공간들. 공간은 1024블록씩 떨어져 있어 서로 보이지 않는다. */
public final class Rooms {

    private static final int SPACING = 1024;
    private static final int NOON = 6000;
    /** 한 틱에 방을 짓는 시간(나노초). */
    private static final long BUILD_NANOS = 5_000_000;

    private final Plugin plugin;
    private final World world;
    private final List<Slot> slots = new ArrayList<>();
    private final Map<Slot, RoomBuilder> building = new LinkedHashMap<>();
    /** 맵이 바뀌었을 때 옛 공간과 섞이지 않게, 한 번 쓴 자리는 서버를 다시 켤 때까지 쓰지 않는다. */
    private int nextIndex;

    public Rooms(Plugin plugin, String worldName) {
        this.plugin = plugin;
        this.world = open(plugin, worldName);
    }

    private static World open(Plugin plugin, String name) {
        World loaded = Bukkit.getWorld(name);
        // 유저가 다니는 월드를 적었다면, 저장을 끄는 순간 그 월드의 기록이 사라진다
        if (loaded != null && !isOurs(loaded)) throw new IllegalStateException("던전 월드로 쓸 수 없습니다. 이미 있는 월드입니다: " + name);
        World world = new WorldCreator(name).generator(new VoidGenerator()).generateStructures(false).createWorld();
        if (world == null) throw new IllegalStateException("던전 월드를 만들지 못했습니다: " + name);
        world.setAutoSave(false);
        if (world.getDifficulty() == Difficulty.PEACEFUL) world.setDifficulty(Difficulty.NORMAL); // 평화로움이면 보스가 사라진다
        world.setTime(NOON);
        for (String rule : List.of("advance_time", "advance_weather", "spawn_mobs", "mob_griefing", "show_death_messages", "fall_damage")) setRule(plugin, world, rule, false);
        for (String rule : List.of("keep_inventory", "immediate_respawn")) setRule(plugin, world, rule, true);
        world.setGameRule(GameRule.RANDOM_TICK_SPEED, 0);
        return world;
    }

    /** 플러그인만 다시 켜면 클래스가 새로 읽히므로 이름으로 비교한다. */
    private static boolean isOurs(World world) {
        return world.getGenerator() != null && world.getGenerator().getClass().getName().equals(VoidGenerator.class.getName());
    }

    /** 상수의 이름이 Spigot과 Paper에서 서로 달라서, 게임 안에서 쓰는 이름으로 찾는다. */
    @SuppressWarnings("unchecked")
    private static void setRule(Plugin plugin, World world, String name, boolean value) {
        GameRule<Boolean> rule = (GameRule<Boolean>) Registry.GAME_RULE.get(NamespacedKey.minecraft(name));
        if (rule == null) plugin.getLogger().warning("던전 월드에 게임 규칙 " + name + "을(를) 정하지 못했습니다.");
        else world.setGameRule(rule, value);
    }

    public World world() {
        return world;
    }

    /** 서버는 꺼질 때 저장을 끈 월드도 저장하므로, 그 전에 저장하지 않고 내린다. 유저가 남아 있으면 내리지 못한다. */
    public void close() {
        if (!Bukkit.unloadWorld(world, false)) plugin.getLogger().warning("던전 월드를 내리지 못했습니다. 다음에 켤 때는 남은 방을 피해 새 자리에 짓습니다.");
    }

    /**
     * 빈 공간을 빌리고, 없으면 짓기 시작한다. 맵에 그 방이 없으면 둥근 돌 방으로 대신한다.
     *
     * @param max 공간의 최대 수
     * @return 자리가 없으면 null
     */
    public Slot acquire(Room wanted, int max) {
        List<Slot> idle = slots.stream().filter(slot -> !slot.busy).toList();
        if (slots.size() >= max && idle.isEmpty()) return null;
        Room room = resolve(wanted);
        Slot chosen = idle.stream().filter(slot -> slot.layout().equals(room.layout())).findFirst().orElse(null);
        if (chosen == null) {
            if (slots.size() >= max) discard(idle.getFirst());
            chosen = create(room.layout());
        }
        chosen.room = room;
        chosen.busy = true;
        return chosen;
    }

    private Room resolve(Room wanted) {
        String problem = wanted.findMapProblem();
        if (problem == null) return wanted;
        plugin.getLogger().warning("방 " + wanted.name() + "을(를) 둥근 돌 방으로 대신합니다. " + problem);
        return wanted.withoutMap();
    }

    private Slot create(Room.Layout layout) {
        while (hasLeftover(layout, nextIndex)) nextIndex++;
        int offsetX = nextIndex++ * SPACING - (layout.minX() >> 4 << 4);
        int offsetZ = -(layout.minZ() >> 4 << 4);
        Slot slot = new Slot(world, layout, offsetX, offsetZ);
        slots.add(slot);
        World source = layout.generated() ? null : Bukkit.getWorld(layout.world());
        building.put(slot, new RoomBuilder(plugin, source, world, layout, offsetX, offsetZ));
        return slot;
    }

    /** 서버가 갑자기 꺼졌거나 관리자가 월드를 저장하면 전에 지은 방이 남아 있을 수 있다. 그 위에 지으면 섞인다. */
    private boolean hasLeftover(Room.Layout layout, int index) {
        int chunksX = (layout.maxX() >> 4) - (layout.minX() >> 4);
        int chunksZ = (layout.maxZ() >> 4) - (layout.minZ() >> 4);
        for (int x = 0; x <= chunksX; x++) {
            for (int z = 0; z <= chunksZ; z++) if (world.isChunkGenerated((index * SPACING >> 4) + x, z)) return true;
        }
        return false;
    }

    /** 다음 파티가 쓸 수 있게 유저가 아닌 것을 모두 치운다. */
    public void release(Slot slot) {
        slot.busy = false;
        if (slot.outdated) discard(slot);
        else clear(slot);
    }

    private void clear(Slot slot) {
        for (Entity entity : world.getEntities()) if (!(entity instanceof Player) && slot.contains(entity.getLocation())) entity.remove();
    }

    /** 다음에 열 때 맵을 다시 복사한다. 지금 쓰는 공간은 그대로 둔다. */
    public int refresh() {
        List<Slot> idle = slots.stream().filter(slot -> !slot.busy).toList();
        idle.forEach(this::discard);
        slots.forEach(slot -> slot.outdated = true);
        return idle.size();
    }

    private void discard(Slot slot) {
        clear(slot);
        building.remove(slot);
        slots.remove(slot);
        Room.Layout layout = slot.layout();
        for (int x = layout.minX() + slot.offsetX >> 4; x <= layout.maxX() + slot.offsetX >> 4; x++) {
            for (int z = layout.minZ() + slot.offsetZ >> 4; z <= layout.maxZ() + slot.offsetZ >> 4; z++) world.removePluginChunkTicket(x, z, plugin);
        }
    }

    /** 매 틱 부른다. */
    public void tick() {
        if (building.isEmpty()) return;
        Map.Entry<Slot, RoomBuilder> next = building.entrySet().iterator().next();
        if (!next.getValue().build(System.nanoTime() + BUILD_NANOS)) return;
        next.getKey().ready = true;
        building.remove(next.getKey());
    }
}
