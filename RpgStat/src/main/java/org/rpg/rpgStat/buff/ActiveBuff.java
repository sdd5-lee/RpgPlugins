package org.rpg.rpgStat.buff;

import org.rpg.rpgStat.api.BuffView;

import java.util.UUID;

/** 대상에게 걸려 있는 효과 하나. */
public final class ActiveBuff {

    private final BuffDefinition definition;
    private final int tier;
    private final UUID source;
    /** 건 순간의 공격력과 마법 공격력 중 높은 값. 지속 피해는 이 값으로 계산한다. */
    private final double sourceAttack;
    private int remainingTicks;
    private int ticksToPeriodic;
    private double shield;
    private int potionsUsed;

    public ActiveBuff(BuffDefinition definition, int tier, int remainingTicks, UUID source, double sourceAttack, double shield) {
        this.definition = definition;
        this.tier = tier;
        this.remainingTicks = remainingTicks;
        this.source = source;
        this.sourceAttack = sourceAttack;
        this.shield = shield;
        this.ticksToPeriodic = definition.periodic() == null ? 0 : definition.periodic().intervalTicks();
    }

    public BuffDefinition definition() {
        return definition;
    }

    public int tier() {
        return tier;
    }

    public UUID source() {
        return source;
    }

    public double sourceAttack() {
        return sourceAttack;
    }

    public int remainingTicks() {
        return remainingTicks;
    }

    public double shield() {
        return shield;
    }

    public int potionsUsed() {
        return potionsUsed;
    }

    public void setPotionsUsed(int potionsUsed) {
        this.potionsUsed = potionsUsed;
    }

    /** 보호막이 대신 받은 만큼 줄인다. */
    public void consumeShield(double amount) {
        shield = Math.max(0, shield - amount);
    }

    public boolean isShieldBroken() {
        return shield <= 0 && BuffDefinition.at(definition.shield(), tier) > 0;
    }

    /** 같은 단계를 다시 걸었을 때. 피해 주기는 유지해서 연속으로 걸어도 주기가 밀리지 않는다. */
    public ActiveBuff renewed(ActiveBuff newer) {
        ActiveBuff result = new ActiveBuff(definition, tier, Math.max(remainingTicks, newer.remainingTicks),
                newer.source, newer.sourceAttack, newer.shield);
        result.ticksToPeriodic = ticksToPeriodic;
        result.potionsUsed = potionsUsed;
        return result;
    }

    /** 걸려 있는 동안 설정이 바뀌었을 때. 남은 시간과 보호막은 그대로다. */
    public ActiveBuff withDefinition(BuffDefinition next) {
        ActiveBuff result = new ActiveBuff(next, tier, remainingTicks, source, sourceAttack, shield);
        if (next.periodic() != null && definition.periodic() != null) result.ticksToPeriodic = Math.min(ticksToPeriodic, result.ticksToPeriodic);
        result.potionsUsed = potionsUsed;
        return result;
    }

    /** 시간을 흘려보내고, 이번에 주기 효과가 발동하면 true. */
    public boolean advance(int ticks) {
        if (!definition.persistent()) remainingTicks -= ticks;
        if (definition.periodic() == null) return false;
        ticksToPeriodic -= ticks;
        if (ticksToPeriodic > 0) return false;
        ticksToPeriodic += definition.periodic().intervalTicks();
        return true;
    }

    public BuffView view() {
        return new BuffView(definition.id(), definition.name(), definition.harmful(), tier, remainingTicks, source,
                definition.persistent(), potionsUsed, definition.potionLimit(tier));
    }
}
