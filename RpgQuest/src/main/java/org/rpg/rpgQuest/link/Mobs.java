package org.rpg.rpgQuest.link;

import org.bukkit.entity.Entity;

import java.util.Set;

/** RpgMob의 몬스터. RpgMob이 없으면 {@link #NONE}을 쓴다. */
public interface Mobs {

    Mobs NONE = new Mobs() {
        @Override
        public Set<String> ids() {
            return Set.of();
        }

        @Override
        public String idOf(Entity entity) {
            return null;
        }
    };

    /** 등록된 몬스터의 이름. */
    Set<String> ids();

    /** RPG 몬스터가 아니면 null. */
    String idOf(Entity entity);
}
