package org.rpg.rpgDungeon.room;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.rpg.rpgDungeon.content.Point;
import org.rpg.rpgDungeon.content.Room;
import org.rpg.rpgDungeon.content.Room.Layout;

/** 파티 하나가 쓰는 공간. 방의 복사본이 들어 있고, 같은 모양의 방이면 다음 파티가 다시 쓴다. */
public final class Slot {

    private final World world;
    private final Layout layout;
    /** 지금 빌린 던전의 방. 들어오는 자리와 기믹의 자리가 있다. */
    Room room;
    final int offsetX;
    final int offsetZ;
    boolean busy;
    boolean ready;
    /** 그사이 맵이 바뀌어서, 다 쓰면 버린다. */
    boolean outdated;

    Slot(World world, Layout layout, int offsetX, int offsetZ) {
        this.world = world;
        this.layout = layout;
        this.offsetX = offsetX;
        this.offsetZ = offsetZ;
    }

    public Room room() {
        return room;
    }

    Layout layout() {
        return layout;
    }

    /** 다 지었으면 true. 그전에는 들어가면 안 된다. */
    public boolean ready() {
        return ready;
    }

    public World world() {
        return world;
    }

    /** 맵의 좌표를 이 공간의 좌표로 바꾼다. */
    public Location at(Point point) {
        return new Location(world, point.x() + offsetX, point.y(), point.z() + offsetZ, point.yaw(), point.pitch());
    }

    public Block blockAt(Point point) {
        return at(point).getBlock();
    }

    public boolean contains(Location location) {
        return world.equals(location.getWorld()) && layout.contains(location.getX() - offsetX, location.getY(), location.getZ() - offsetZ);
    }
}
