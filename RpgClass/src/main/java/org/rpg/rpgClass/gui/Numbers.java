package org.rpg.rpgClass.gui;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class Numbers {

    private Numbers() {
    }

    /** 소수 셋째 자리까지, 끝의 0은 뺀다. 예: 0.025, 1, 12.5 */
    static String format(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
