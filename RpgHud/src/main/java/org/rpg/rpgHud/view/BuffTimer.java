package org.rpg.rpgHud.view;

import org.rpg.rpgHud.draw.HudFrame;
import org.rpg.rpgStat.api.BuffView;

/** 걸려 있는 효과 하나가 얼마나 지났는지 센다. RpgStat은 남은 시간만 알려 준다. */
final class BuffTimer {

    private static final int SECOND = 20;
    private static final int BLINK_TICKS = 3 * SECOND;
    private static final int BLINK_SPEED = 6;
    /** 그림에 쓸 수 있는 가장 긴 초. 이보다 길면 분으로 쓴다. */
    private static final int MAX_SECONDS = 99;
    /** 그림의 테두리를 뺀 칸 수. RpgHud/art의 icon_shade와 같다. */
    private static final int SHADES = 13;

    private int full;
    private int last;
    private int tier;

    /** @return 새로 걸렸거나 단계가 올랐으면 true */
    boolean update(BuffView view) {
        boolean stronger = view.tier() > tier;
        if (stronger || view.remainingTicks() > last) full = view.remainingTicks();
        last = view.remainingTicks();
        tier = view.tier();
        return stronger;
    }

    HudFrame.Buff frame(BuffView view, long time) {
        if (view.persistent()) {
            String potions = view.potionLimit() < 0 ? "" : view.potionsUsed() + "/" + view.potionLimit();
            return new HudFrame.Buff(view.id(), view.displayName(), view.harmful(), view.tier(), 0, false, potions);
        }
        int shade = full <= 0 ? 0 : Math.clamp((long) SHADES * (full - last) / full, 0, SHADES);
        boolean blink = last <= BLINK_TICKS && time / BLINK_SPEED % 2 == 0;
        return new HudFrame.Buff(view.id(), view.displayName(), view.harmful(), view.tier(), shade, blink, time(last));
    }

    /** 남은 시간. 예: 45, 3m */
    static String time(int ticks) {
        int seconds = Math.ceilDiv(Math.max(0, ticks), SECOND);
        return seconds <= MAX_SECONDS ? String.valueOf(seconds) : seconds / 60 + "m";
    }
}
