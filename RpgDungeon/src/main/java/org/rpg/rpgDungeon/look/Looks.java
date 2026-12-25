package org.rpg.rpgDungeon.look;

import org.bukkit.Color;
import org.bukkit.entity.LivingEntity;
import org.rpg.rpgMob.api.EffectArea;
import org.rpg.rpgMob.api.FloorMark;
import org.rpg.rpgMob.api.RpgMobApi;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;

/**
 * 보스와 패턴의 이펙트. {@code RPGBOSS_<이름>_<때>}라는 MythicMobs 스킬이고, 파일은 MythicMobs의 boss.skill.yml이다.
 * 그 때의 스킬이 없으면 아무것도 나오지 않는다.
 */
public record Looks(RpgMobApi mobs) {

    /** 이펙트를 정하지 않은 보스와 패턴이 쓰는 것. */
    public static final String BASIC = "basic";

    /** 이펙트가 나오는 때. */
    public enum Phase {
        // 패턴
        WARN("예고", 0, Color.fromRGB(255, 40, 25)), HIT("때리는 순간"), POOL("남은 장판", 10, Color.fromRGB(150, 30, 170)), SUMMON("부하가 나온 자리"),
        // 보스
        SPAWN("나타날 때"), ENRAGE("발악할 때"), RAGE("발악하는 동안", 20), STUN("쓰러진 동안", 10), DEATH("죽을 때"),
        // 기믹. LOOP는 보스에게, SPOT은 설 자리나 붙잡힌 사람에게. 가야 하는 자리는 위험한 자리와 헷갈리지 않게 붉은색을 쓰지 않는다
        START("기믹 시작"), LOOP("기믹을 하는 동안", 10), SPOT("기믹의 자리", 10, Color.fromRGB(255, 200, 40)), DONE("기믹 성공"), FAIL("기믹 실패");

        private final String displayName;
        private final int every;
        private final Color floor;

        Phase(String displayName) {
            this(displayName, 0);
        }

        Phase(String displayName, int every) {
            this(displayName, every, null);
        }

        Phase(String displayName, int every, Color floor) {
            this.displayName = displayName;
            this.every = every;
            this.floor = floor;
        }

        String displayName() {
            return displayName;
        }

        /** 이어지는 동안 다시 부르는 간격(틱). 한 번만 부르는 것은 0. */
        public int every() {
            return every;
        }

        /** 바닥을 칠하는 색. 칠하지 않으면 null. */
        Color floor() {
            return floor;
        }

        private String suffix() {
            return "_" + name().toLowerCase(Locale.ROOT);
        }
    }

    /** 없는 이펙트면 false. */
    public boolean play(LivingEntity caster, String look, Phase phase, EffectArea area) {
        return mobs.playEffect(caster, skill(look, phase), area);
    }

    /** 바닥에 자리를 칠한다. 바닥을 칠하는 때에만 쓴다. */
    public FloorMark mark(Phase phase, EffectArea area) {
        return mobs.markFloor(area, phase.floor());
    }

    private static String skill(String look, Phase phase) {
        return RpgMobApi.BOSS_EFFECT + look + phase.suffix();
    }

    /** MythicMobs에 있는 이펙트의 이름 전체. */
    public SortedSet<String> names() {
        Set<String> skills = mobs.getSkillNames();
        SortedSet<String> result = new TreeSet<>();
        for (Phase phase : Phase.values()) {
            for (String skill : skills) {
                if (!skill.startsWith(RpgMobApi.BOSS_EFFECT) || !skill.endsWith(phase.suffix())) continue;
                result.add(skill.substring(RpgMobApi.BOSS_EFFECT.length(), skill.length() - phase.suffix().length()));
            }
        }
        return result;
    }

    /** 이 이펙트에 있는 때. */
    Phase[] phases(String look) {
        Set<String> skills = mobs.getSkillNames();
        return Arrays.stream(Phase.values()).filter(phase -> skills.contains(skill(look, phase))).toArray(Phase[]::new);
    }
}
