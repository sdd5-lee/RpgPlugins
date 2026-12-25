package org.rpg.rpgMob.mob;

import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;

import java.util.Set;

/** 몬스터를 실제로 만드는 플러그인. MythicMobs가 없으면 {@link #NONE}을 쓴다. */
public interface MobEngine {

    boolean exists(String mob);

    /** 만들 수 있는 몬스터의 이름 전체. */
    Set<String> names();

    /** 다른 플러그인이 막았으면 null. */
    LivingEntity spawn(String mob, Location location, int level);

    /** 걸어서 가게 한다. */
    void walk(LivingEntity mob, Location to);

    /** 자리가 생기기 전에 사냥터 명령어로 만든 스포너의 수. */
    int oldSpawners();

    /** @return 지운 수 */
    int removeOldSpawners();

    MobEngine NONE = new MobEngine() {
        @Override
        public boolean exists(String mob) {
            return false;
        }

        @Override
        public Set<String> names() {
            return Set.of();
        }

        @Override
        public LivingEntity spawn(String mob, Location location, int level) {
            throw new IllegalArgumentException("MythicMobs가 없어서 몬스터를 부를 수 없습니다.");
        }

        @Override
        public void walk(LivingEntity mob, Location to) {
        }

        @Override
        public int oldSpawners() {
            return 0;
        }

        @Override
        public int removeOldSpawners() {
            return 0;
        }
    };
}
