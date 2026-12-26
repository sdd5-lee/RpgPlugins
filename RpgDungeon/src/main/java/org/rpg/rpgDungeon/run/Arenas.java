package org.rpg.rpgDungeon.run;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.List;

/** 던전과 완드로 소환한 보스를 함께 찾는다. */
public record Arenas(Runs runs, FieldBosses fields) {

    /** 이 유저가 싸우는 자리. 던전은 하나뿐이고, 소환한 보스는 여럿이 겹칠 수 있다. */
    public List<? extends Arena> of(Player player) {
        Run run = runs.of(player);
        return run != null ? List.of(run) : fields.of(player);
    }

    /** 이 엔티티가 보스나 그 부하인 자리. 아니면 null. */
    public Arena ofMob(Entity entity) {
        Run run = runs.ofMob(entity);
        return run != null ? run : fields.ofMob(entity);
    }

    /** 쓰러지거나 붙잡히지 않아서 공격하고 스킬을 쓸 수 있는지. */
    public boolean canAct(Player player) {
        return of(player).stream().allMatch(arena -> arena.canAct(player));
    }

    public boolean canMove(Player player) {
        return of(player).stream().allMatch(arena -> arena.member(player).canMove());
    }
}
