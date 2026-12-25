package org.rpg.rpgSkill.cast;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.rpg.rpgSkill.skill.SkillDefinition;

import java.util.function.IntSupplier;

/** 시전 한 번. 여러 번 때리는 스킬이나 투사체가 끝날 때까지 같은 객체를 쓴다. */
public final class SkillCast {

    private final Player caster;
    private final SkillDefinition skill;
    private final int level;
    private final LivingEntity target;
    private final boolean passive;
    private final boolean free;
    private final IntSupplier life;
    private final int startedLife;
    private boolean failed;
    private boolean multiHitDone;

    /** @param life 죽거나 나갈 때마다 바뀌는 수. 바뀌면 남은 타격을 멈춘다 */
    public SkillCast(Player caster, SkillDefinition skill, int level, LivingEntity target, boolean passive, boolean free,
                     IntSupplier life) {
        this.caster = caster;
        this.skill = skill;
        this.level = level;
        this.target = target;
        this.passive = passive;
        this.free = free;
        this.life = life;
        this.startedLife = life.getAsInt();
    }

    public Player caster() {
        return caster;
    }

    public SkillDefinition skill() {
        return skill;
    }

    public int level() {
        return level;
    }

    /** 시전할 때 정해진 대상. 없으면 null. */
    public LivingEntity target() {
        return target;
    }

    /** 패시브가 저절로 발동한 시전이면 true. 여기서 준 피해는 다른 패시브를 발동하지 않는다. */
    public boolean passive() {
        return passive;
    }

    /** 재사용 대기 없이 나간 시전이면 true. */
    public boolean free() {
        return free;
    }

    /** 숫자나 values의 이름을 스킬 레벨에 맞는 수치로 바꾼다. */
    public double value(String nameOrNumber) {
        return skill.value(nameOrNumber, level);
    }

    public boolean active() {
        return caster.isOnline() && !caster.isDead() && life.getAsInt() == startedLife;
    }

    /** 시전할 수 없었다고 표시한다. 재사용 대기를 시작하지 않는다. */
    public void fail() {
        failed = true;
    }

    public boolean failed() {
        return failed;
    }

    /** 처음 부를 때만 true. 한 번의 시전에서 여러 명 적중 효과가 두 번 발동하지 않게 한다. */
    boolean claimMultiHit() {
        if (multiHitDone) return false;
        multiHitDone = true;
        return true;
    }
}
