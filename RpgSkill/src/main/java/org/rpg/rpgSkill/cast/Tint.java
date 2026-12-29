package org.rpg.rpgSkill.cast;

import org.bukkit.Color;
import org.rpg.rpgStat.api.DamageKind;

import java.util.Locale;

/** 스킬의 움직임을 그리는 색. 스킬에 적은 입자와 어울리는 색을 고르므로 스킬 파일을 고치지 않아도 된다. */
final class Tint {

    private static final Color PHYSICAL = Color.fromRGB(0xFF7A45);
    private static final Color MAGIC = Color.fromRGB(0xA56BFF);

    private Tint() {
    }

    /** color=RRGGBB를 적었으면 그 색. */
    static Color of(SkillCast cast, Params params) {
        String text = params.text("color", null);
        if (text != null) {
            try {
                return Color.fromRGB(Integer.parseInt(text.replace("#", ""), 16));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("color는 FF8800처럼 적습니다: " + text);
            }
        }
        return switch (params.text("particle", "").toUpperCase(Locale.ROOT)) {
            case "END_ROD", "GLOW" -> Color.fromRGB(0xFFE9A8);
            case "ELECTRIC_SPARK" -> Color.fromRGB(0x7FD4FF);
            case "SNOWFLAKE", "CLOUD", "SPLASH" -> Color.fromRGB(0x8FDCFF);
            case "TOTEM_OF_UNDYING", "HAPPY_VILLAGER" -> Color.fromRGB(0x7BEB6B);
            case "HEART" -> Color.fromRGB(0xFF8FB0);
            case "FLAME", "LAVA", "EXPLOSION" -> Color.fromRGB(0xFF8A1F);
            case "DAMAGE_INDICATOR" -> Color.fromRGB(0xE0303A);
            case "SOUL_FIRE_FLAME", "SOUL" -> Color.fromRGB(0x3FE0D8);
            case "WITCH", "PORTAL", "ENCHANT" -> MAGIC;
            case "SMOKE", "LARGE_SMOKE" -> Color.fromRGB(0x8C7AA8);
            default -> cast.skill().kind() == DamageKind.MAGIC ? MAGIC : PHYSICAL;
        };
    }
}
