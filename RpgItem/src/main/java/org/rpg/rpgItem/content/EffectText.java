package org.rpg.rpgItem.content;

import org.rpg.rpgStat.api.DamageKind;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 설명을 적지 않은 능력의 설명을 수치로 만든다. */
public final class EffectText {

    private EffectText() {
    }

    static List<String> describe(EffectDef effect, Map<String, String> buffNames) {
        List<String> lines = new ArrayList<>();
        lines.add(effect.trigger().phrase() + (effect.chance() < 100 ? " " + number(effect.chance()) + "% 확률로" : "") + " 발동"
                + (effect.cooldownSeconds() > 0 ? " (" + number(effect.cooldownSeconds()) + "초마다)" : ""));
        if (effect.selfHealthBelow() < 100) lines.add("· 자신의 체력이 " + number(effect.selfHealthBelow()) + "% 이하일 때만");
        if (effect.targetHealthBelow() < 100) lines.add("· 대상의 체력이 " + number(effect.targetHealthBelow()) + "% 이하일 때만");
        for (EffectDef.Action action : effect.actions()) {
            String line = describe(action, buffNames);
            if (line != null) lines.add("· " + line);
        }
        return List.copyOf(lines);
    }

    /** 유저에게 보여 줄 것이 없으면 null. 명령어는 유저가 알 필요가 없는 내용이라 보여 주지 않는다. */
    private static String describe(EffectDef.Action action, Map<String, String> buffNames) {
        return switch (action) {
            case EffectDef.Damage damage -> {
                String where = damage.radius() <= 0 ? "대상에게" : (damage.aroundTarget() ? "대상 주변 " : "주변 ") + number(damage.radius()) + "칸에";
                String kind = damage.kind() == null ? "" : damage.kind() == DamageKind.MAGIC ? "마법 " : "물리 ";
                yield where + " " + number(damage.power()) + "% " + kind + "피해";
            }
            case EffectDef.Buff buff -> (buff.onTarget() ? "대상에게 " : "자신에게 ") + buffNames.get(buff.buff()) + " " + "I".repeat(buff.tier())
                    + (buff.seconds() > 0 ? " " + number(buff.seconds()) + "초" : "");
            case EffectDef.Heal heal -> "최대 체력의 " + number(heal.percent()) + "% 회복";
            case EffectDef.Push push -> push.power() < 0 ? "대상을 끌어당김" : "대상을 밀쳐냄";
            case EffectDef.Mark mark -> switch (mark.mark()) {
                case "skill-echo" -> "다음 스킬이 한 번 더 나감";
                case "skill-echo-attack" -> "다음 공격 스킬이 한 번 더 나감";
                case "skill-echo-heal" -> "다음 치유 스킬이 한 번 더 나감";
                default -> null;
            };
            case EffectDef.RunCommand ignored -> null;
            case EffectDef.Lightning ignored -> null;
            case EffectDef.PlaySound ignored -> null;
            case EffectDef.ShowParticle ignored -> null;
        };
    }

    /** 소수점 아래 두 자리까지, 필요 없는 0은 뺀다. */
    public static String number(double value) {
        return new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT)).format(value);
    }
}
