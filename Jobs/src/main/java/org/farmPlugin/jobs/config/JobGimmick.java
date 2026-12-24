package org.farmPlugin.jobs.config;


public class JobGimmick {
    private final double luckyBoxChance;
    private final String extraDrop;
    private final double extraChance;
    private final double qualityChance; // 농부용 등급 아이템 확률

    public JobGimmick( double luckyBoxChance, String extraDrop, double extraChance, double qualityChance) {
        this.luckyBoxChance = luckyBoxChance;
        this.extraDrop = extraDrop;
        this.extraChance = extraChance;
        this.qualityChance = qualityChance;
    }

    public double getLuckyBoxChance() { return luckyBoxChance; }
    public String getExtraDrop() { return extraDrop; }
    public double getExtraChance() { return extraChance; }
    public double getQualityChance() { return qualityChance; }
}