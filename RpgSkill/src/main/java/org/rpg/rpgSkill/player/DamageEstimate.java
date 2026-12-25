package org.rpg.rpgSkill.player;

import java.util.List;
import java.util.Locale;

/** 지금 스탯으로 스킬이 줄 피해. 적의 방어력은 빼지 않았다. 여러 번 때리는 스킬은 모두 더한 값이다. */
public record DamageEstimate(long normal, long critical) {

    /** 스킬 설명 아래에 붙이는 줄. */
    public List<String> lines() {
        return List.of("§7내 피해: §c" + format(normal) + " §7(치명타 §c" + format(critical) + "§7)", "§8적의 방어력만큼 줄어듭니다.");
    }

    private static String format(long number) {
        return String.format(Locale.KOREA, "%,d", number);
    }
}
