package org.rpg.rpgStat.core;

/** 레벨과 포인트 규칙. {@code statCap}은 일반 스탯 하나에 찍을 수 있는 최대 포인트다. 초월 레벨은 일반 최고 레벨의 바로 다음 레벨이다. */
public record LevelRules(int maxLevel, int pointsPerLevel, int ascendPoints, int statCap) {

    public int ascendedLevel() {
        return maxLevel + 1;
    }

    /** 그 레벨까지 받은 포인트의 합. 저장하지 않고 항상 레벨로 계산해서 중복 지급되지 않는다. */
    public int totalPoints(int level) {
        int normal = (Math.min(level, maxLevel) - 1) * pointsPerLevel;
        return normal + (level >= ascendedLevel() ? ascendPoints : 0);
    }

    /** 저장 파일 등에서 읽은 레벨을 허용 범위로 맞춘다. */
    public int clamp(int level) {
        return Math.clamp(level, 1, ascendedLevel());
    }
}
