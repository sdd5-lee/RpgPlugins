package org.rpg.rpgDungeon.run;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.rpg.rpgDungeon.content.Boss;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;

/** 완드로 소환해 아직 살아 있는 보스들. */
public final class FieldBosses {

    private final Services services;
    private final List<FieldBoss> alive = new ArrayList<>();

    public FieldBosses(Services services) {
        this.services = services;
    }

    // ==========================================
    // 조회
    // ==========================================

    public List<FieldBoss> all() {
        return Collections.unmodifiableList(alive);
    }

    /** 이 유저가 가까이 있는 보스들. */
    public List<FieldBoss> of(Player player) {
        return alive.stream().filter(boss -> boss.member(player) != null).toList();
    }

    /** 이 엔티티가 소환한 보스나 그 부하일 때. 아니면 null. */
    public FieldBoss ofMob(Entity entity) {
        return alive.stream().filter(boss -> boss.isMob(entity)).findFirst().orElse(null);
    }

    // ==========================================
    // 소환하고 없애기
    // ==========================================

    /** @return 부르지 못했으면 null. 이유는 로그에 남는다 */
    public FieldBoss summon(Boss boss, Location place) {
        // 유저가 멀어져도 보스가 청크와 함께 사라지지 않게 한다
        place.getWorld().addPluginChunkTicket(place.getBlockX() >> 4, place.getBlockZ() >> 4, services.plugin());
        FieldBoss summoned = new FieldBoss(services, boss, place);
        alive.add(summoned);
        if (summoned.start()) return summoned;
        summoned.close();
        sweep();
        return null;
    }

    public void closeAll() {
        alive.forEach(FieldBoss::close);
        sweep();
    }

    /** 매 틱 부른다. */
    public void tick() {
        for (FieldBoss boss : List.copyOf(alive)) {
            try {
                boss.tick();
            } catch (RuntimeException e) {
                services.plugin().getLogger().log(Level.SEVERE, boss.label() + "에서 문제가 생겨 없앱니다.", e);
                boss.close();
            }
        }
        sweep();
    }

    private void sweep() {
        for (FieldBoss boss : List.copyOf(alive)) {
            if (!boss.isClosed()) continue;
            alive.remove(boss);
            Location center = boss.center();
            if (alive.stream().noneMatch(other -> isSameChunk(other.center(), center))) {
                center.getWorld().removePluginChunkTicket(center.getBlockX() >> 4, center.getBlockZ() >> 4, services.plugin());
            }
        }
    }

    private static boolean isSameChunk(Location first, Location second) {
        return first.getWorld().equals(second.getWorld()) && first.getBlockX() >> 4 == second.getBlockX() >> 4 && first.getBlockZ() >> 4 == second.getBlockZ() >> 4;
    }
}
