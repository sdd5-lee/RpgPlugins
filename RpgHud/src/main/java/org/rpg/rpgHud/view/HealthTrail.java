package org.rpg.rpgHud.view;

/**
 * 체력이 바뀐 것을 눈으로 따라갈 수 있게, 바로 전의 체력이 천천히 따라오게 한다. 값은 최대 체력에 대한 비율이다.
 */
final class HealthTrail {

    /** 잃은 만큼을 잠깐 그대로 보여 주는 횟수. */
    private static final int HOLD = 4;
    private static final double SPEED = 0.25;
    private static final double SLOWEST = 0.015;

    private double before;
    private double now;
    private int hold;

    HealthTrail(double ratio) {
        reset(ratio);
    }

    void reset(double ratio) {
        before = now = ratio;
        hold = 0;
    }

    void update(double ratio) {
        if (ratio < now) hold = HOLD;
        now = ratio;
        if (now < before && hold-- > 0) return;
        double gap = now - before;
        double step = Math.max(SLOWEST, Math.abs(gap) * SPEED);
        before = Math.abs(gap) <= step ? now : before + Math.copySign(step, gap);
    }

    /** 채워서 그릴 끝. */
    double fill() {
        return Math.min(before, now);
    }

    /** 방금 회복한 만큼의 끝. */
    double heal() {
        return now;
    }

    /** 방금 잃은 만큼의 끝. */
    double trail() {
        return Math.max(before, now);
    }
}
