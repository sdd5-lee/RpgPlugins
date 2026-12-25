package org.rpg.rpgStat.player;

import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.core.LevelRules;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 저장하는 유저 정보. 합산된 스탯은 저장하지 않는다. */
public final class PlayerData {

    /** 저장된 버프. 접속을 끊은 동안에는 시간이 흐르지 않는다. */
    public record SavedBuff(String id, int tier, int ticks, UUID source, double sourceAttack, double shield,
                            int potionsUsed) {
    }

    private int level = 1;
    /** 관리자가 따로 더하거나 뺀 포인트. */
    private int bonusPoints;
    private final EnumMap<GeneralStat, Integer> points = new EnumMap<>(GeneralStat.class);
    /** 레벨업 말고 포인트를 받은 출처와 양. */
    private final Map<String, Integer> grants = new LinkedHashMap<>();
    private double healthRatio = 1;
    private List<SavedBuff> buffs = new ArrayList<>();
    private boolean dirty;

    public int level() {
        return level;
    }

    public void setLevel(int level) {
        this.level = level;
        dirty = true;
    }

    public int bonusPoints() {
        return bonusPoints;
    }

    public void setBonusPoints(int bonusPoints) {
        this.bonusPoints = bonusPoints;
        dirty = true;
    }

    public int points(GeneralStat stat) {
        return points.getOrDefault(stat, 0);
    }

    public Map<GeneralStat, Integer> points() {
        return points;
    }

    public void setPoints(GeneralStat stat, int amount) {
        if (amount < 0) throw new IllegalArgumentException("포인트는 음수가 될 수 없습니다: " + amount);
        points.put(stat, amount);
        dirty = true;
    }

    public Map<String, Integer> grants() {
        return Collections.unmodifiableMap(grants);
    }

    public void addGrant(String source, int amount) {
        grants.put(source, amount);
        dirty = true;
    }

    public int spentPoints() {
        int total = 0;
        for (int amount : points.values()) total += amount;
        return total;
    }

    public int availablePoints(LevelRules rules) {
        int granted = 0;
        for (int amount : grants.values()) granted += amount;
        return rules.totalPoints(level) + bonusPoints + granted - spentPoints();
    }

    /** 찍은 포인트를 모두 되돌리고 그 수를 돌려준다. */
    public int clearPoints() {
        int spent = spentPoints();
        points.clear();
        dirty = true;
        return spent;
    }

    public double healthRatio() {
        return healthRatio;
    }

    public void setHealthRatio(double healthRatio) {
        this.healthRatio = healthRatio;
        dirty = true;
    }

    public List<SavedBuff> buffs() {
        return buffs;
    }

    public void setBuffs(List<SavedBuff> buffs) {
        this.buffs = buffs;
        dirty = true;
    }

    /** 바뀐 것이 있으면 true를 돌려주고 표시를 지운다. */
    public boolean takeDirty() {
        boolean result = dirty;
        dirty = false;
        return result;
    }
}
