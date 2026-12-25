package org.rpg.rpgMob.content;

/** 레벨에 따라 일정하게 오르는 값. */
public record Curve(double base, double perLevel) {

    public double at(int level) {
        return base + perLevel * (level - 1);
    }
}
