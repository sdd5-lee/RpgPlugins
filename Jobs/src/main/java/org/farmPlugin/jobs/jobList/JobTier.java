package org.farmPlugin.jobs.jobList;

import java.util.Optional;

public enum JobTier {
    NORMAL("일반", 0.0),
    RARE("레어", 0.333),
    EPIC("에픽", 1.333),
    LEGEND("레전드", 2.333);
    private final String name;
    private final double bonusChance;

    JobTier(String name, double bonusChance) {
        this.name = name;
        this.bonusChance = bonusChance;
    }

    public String getName() { return name; }
    public double getBonusChance() { return bonusChance; }

    public Optional<JobTier> next() {
        int idx = this.ordinal() + 1;
        JobTier[] values = JobTier.values();
        return idx < values.length ? Optional.of(values[idx]) : Optional.empty();
    }
}