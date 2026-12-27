package org.rpg.rpgTrigger.run;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.rpg.rpgTrigger.content.Trigger;
import org.rpg.rpgTrigger.content.Triggers.AreaTrigger;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** 유저가 구역에 들어오는 순간을 찾는다. 걸어서, 이동해서, 다시 태어나서 들어온 것을 모두 같게 본다. */
public final class AreaWatcher {

    /** 마지막으로 본 블록과, 그때 들어가 있던 구역의 이름. */
    private record Seen(UUID world, int x, int y, int z, Set<String> inside) {
        private boolean isAt(Location at) {
            return x == at.getBlockX() && y == at.getBlockY() && z == at.getBlockZ() && world.equals(at.getWorld().getUID());
        }
    }

    private final Supplier<List<AreaTrigger>> areas;
    private final Map<UUID, Seen> seen = new HashMap<>();

    public AreaWatcher(Supplier<List<AreaTrigger>> areas) {
        this.areas = areas;
    }

    /** 매 틱 부른다. 한 칸짜리 구역도 뛰어서 지나칠 수 없게 한다. */
    public void tick(Player player, Consumer<Trigger> onEnter) {
        Seen before = seen.get(player.getUniqueId());
        if (before == null || player.isDead() || player.getGameMode() == GameMode.SPECTATOR || before.isAt(player.getLocation())) return;
        List<AreaTrigger> now = remember(player);
        for (AreaTrigger each : now) if (!before.inside().contains(each.trigger().id())) onEnter.accept(each.trigger());
    }

    /**
     * 지금 있는 구역에는 이미 들어와 있던 것으로 한다. 다음에 나갔다 들어와야 움직인다.
     * 접속했을 때, 트리거를 고쳤을 때, 구역 트리거가 유저를 옮겼을 때 부른다. 서로를 가리키는 두 포털이 끝없이 돌지 않게 하기 위해서다.
     */
    public void settle(Player player) {
        remember(player);
    }

    public void forget(Player player) {
        seen.remove(player.getUniqueId());
    }

    private List<AreaTrigger> remember(Player player) {
        Location at = player.getLocation();
        List<AreaTrigger> now = areas.get().stream().filter(each -> each.area().contains(at)).toList();
        seen.put(player.getUniqueId(), new Seen(at.getWorld().getUID(), at.getBlockX(), at.getBlockY(), at.getBlockZ(),
                now.stream().map(each -> each.trigger().id()).collect(Collectors.toUnmodifiableSet())));
        return now;
    }
}
