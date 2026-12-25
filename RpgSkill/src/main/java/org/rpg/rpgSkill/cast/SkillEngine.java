package org.rpg.rpgSkill.cast;

/** 스킬의 효과를 실행하는 곳. MythicMobs가 없으면 {@link #NONE}을 쓴다. */
public interface SkillEngine {

    SkillEngine NONE = new SkillEngine() {
        @Override
        public boolean exists(String name) {
            return false;
        }

        @Override
        public boolean run(SkillCast cast, String name) {
            return false;
        }
    };

    boolean exists(String name);

    /** 시전하지 못했으면 false. */
    boolean run(SkillCast cast, String name);
}
