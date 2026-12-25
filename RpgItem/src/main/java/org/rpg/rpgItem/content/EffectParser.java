package org.rpg.rpgItem.content;

import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgItem.api.Grade;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 능력 하나를 읽는다.
 *
 * @param buffNames          RpgStat 효과의 이름과 표시 이름
 * @param commandMinCooldown 명령어가 들어 있는 능력의 가장 짧은 재사용 대기(초)
 */
public record EffectParser(Map<String, String> buffNames, double commandMinCooldown) {

    public EffectDef parse(String id, ConfigurationSection section) {
        String triggerId = Yaml.required(section, "trigger");
        Trigger trigger = Trigger.find(triggerId);
        if (trigger == null) throw new IllegalArgumentException("없는 trigger입니다: " + triggerId);
        List<EffectDef.Action> actions = new ArrayList<>();
        for (Map<?, ?> raw : section.getMapList("actions")) actions.add(action(raw));
        if (actions.isEmpty()) throw new IllegalArgumentException("능력이 하는 일(actions)이 하나는 있어야 합니다");

        double cooldown = Yaml.atLeastZero(section, "cooldown", 0);
        if (actions.stream().anyMatch(EffectDef.RunCommand.class::isInstance)) cooldown = Math.max(cooldown, commandMinCooldown);
        EffectDef effect = new EffectDef(id, Yaml.text(section, "name", id),
                section.contains("min-grade") ? Yaml.grade(section, "min-grade") : Grade.LEGENDARY, Yaml.lines(section, "description"),
                trigger, section.getDouble("chance", 100), cooldown,
                section.getDouble("self-health-below", 100), section.getDouble("target-health-below", 100), List.copyOf(actions));
        if (!effect.description().isEmpty()) return effect;
        return new EffectDef(id, effect.name(), effect.minGrade(), EffectText.describe(effect, buffNames), trigger, effect.chance(),
                cooldown, effect.selfHealthBelow(), effect.targetHealthBelow(), effect.actions());
    }

    private EffectDef.Action action(Map<?, ?> raw) {
        String type = String.valueOf(raw.get("type"));
        return switch (type) {
            case "damage" -> new EffectDef.Damage(positive(raw, "power"),
                    raw.get("kind") == null ? null : Yaml.damageKind(string(raw, "kind")), number(raw, "radius", 0).doubleValue(),
                    !"self".equals(raw.get("center")));
            case "buff" -> new EffectDef.Buff(buff(string(raw, "buff")), Math.clamp(number(raw, "tier", 1).intValue(), 1, 3),
                    number(raw, "seconds", 0).doubleValue(), "target".equals(raw.get("target")));
            case "heal" -> new EffectDef.Heal(positive(raw, "percent"));
            case "push" -> new EffectDef.Push(number(raw, "power", 1).doubleValue());
            case "command" -> new EffectDef.RunCommand(CommandText.check(string(raw, "command")), console(raw));
            case "mark" -> new EffectDef.Mark(string(raw, "mark"), positive(raw, "seconds"));
            case "lightning" -> new EffectDef.Lightning();
            case "sound" -> new EffectDef.PlaySound(string(raw, "sound"),
                    number(raw, "volume", 1).floatValue(), number(raw, "pitch", 1).floatValue());
            case "particle" -> new EffectDef.ShowParticle(particle(string(raw, "particle")), number(raw, "count", 20).intValue());
            default -> throw new IllegalArgumentException("없는 action입니다: " + type);
        };
    }

    private String buff(String id) {
        if (!buffNames.containsKey(id)) throw new IllegalArgumentException("RpgStat에 없는 효과입니다: " + id);
        return id;
    }

    /** 잘못 적은 값이 콘솔 권한이 되지 않게, 정해진 두 가지만 받는다. */
    private static boolean console(Map<?, ?> raw) {
        Object as = raw.get("as");
        if (as == null || as.equals("player")) return false;
        if (as.equals("console")) return true;
        throw new IllegalArgumentException("command의 as는 player나 console이어야 합니다: " + as);
    }

    private static Particle particle(String text) {
        Particle particle;
        try {
            particle = Particle.valueOf(text.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("없는 파티클입니다: " + text);
        }
        if (particle.getDataType() != Void.class) throw new IllegalArgumentException("색이나 블록을 정해야 하는 파티클은 쓸 수 없습니다: " + text);
        return particle;
    }

    private static String string(Map<?, ?> raw, String key) {
        if (raw.get(key) instanceof String text && !text.isBlank()) return text;
        throw new IllegalArgumentException(raw.get("type") + "에 " + key + "가 없습니다");
    }

    private static Number number(Map<?, ?> raw, String key, Number fallback) {
        return raw.get(key) instanceof Number number ? number : fallback;
    }

    private static double positive(Map<?, ?> raw, String key) {
        double value = number(raw, key, 0).doubleValue();
        if (value <= 0) throw new IllegalArgumentException(raw.get("type") + "의 " + key + "는 0보다 커야 합니다");
        return value;
    }
}
