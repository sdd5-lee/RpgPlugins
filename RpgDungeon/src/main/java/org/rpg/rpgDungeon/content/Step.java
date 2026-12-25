package org.rpg.rpgDungeon.content;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgStat.api.DamageKind;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** 보스가 하는 동작 하나. */
public sealed interface Step {

    /** 때리는 자리의 모양. */
    enum Shape {
        CONE("부채꼴"), CIRCLE("원"), LINE("직선");

        private final String displayName;

        Shape(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
        }
    }

    /** 어디를 때리는지. */
    enum Aim {
        BOSS("보스에게서"), TARGET("노리는 유저에게"), RANDOM("아무 유저에게나");

        private final String displayName;

        Aim(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
        }
    }

    enum Type {
        HIT("때리기"), PATH("길을 따라 터지기"), SUMMON("부하 부르기"), HUSK("부수면 멈추는 물체"), BUFF("효과 걸기");

        private final String displayName;

        Type(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
        }

        public String id() {
            return idOf(this);
        }
    }

    /** RpgStat의 효과. {@code ticks}가 0이면 효과의 기본 시간. */
    record Effect(String buff, int tier, int ticks) {
    }

    /** 때린 자리에 남는 장판. 1초마다 최대 체력의 {@code percent}%만큼 피해를 준다. */
    record Pool(int ticks, double percent) {
    }

    /**
     * @param range   반지름이나 길이
     * @param warn    때리기 전에 자리를 보여 주는 시간(틱)
     * @param percent 맞는 사람의 최대 체력에 대한 %. 방어력으로 줄어든다
     * @param effect  맞은 사람에게 거는 효과. 없으면 null
     * @param pool    남는 장판. 없으면 null
     */
    record Strike(double range, int warn, double percent, DamageKind kind, Effect effect, Pool pool) {
    }

    /**
     * @param count 아무 유저에게나 때릴 때의 자리 수
     * @param back  뒤쪽을 때리는지
     */
    record Hit(Strike strike, Shape shape, Aim aim, int count, double angle, double width, boolean back) implements Step {
    }

    /**
     * 노리는 유저 쪽으로 뻗은 길을 따라 차례로 터지고, 보스는 길 끝으로 간다.
     *
     * @param interval 터지는 간격(틱)
     * @param hide     가는 동안 땅속에 숨는지
     */
    record Path(Strike strike, double length, int points, int interval, boolean hide) implements Step {
    }

    /** @param max 이보다 많이 살아 있으면 더 부르지 않는다 */
    record Summon(String mob, int count, int max) implements Step {
    }

    /** @param stun 부쉈을 때 보스가 멈추는 시간(틱) */
    record Husk(String mob, int stun) implements Step {
    }

    /** @param self true면 보스에게, 아니면 모든 유저에게 */
    record Buff(Effect effect, boolean self) implements Step {
    }

    // ==========================================
    // 읽기
    // ==========================================

    static Step read(ConfigurationSection section) {
        return switch (find(Type.class, section.getString("type", ""), "동작")) {
            case HIT -> {
                Shape shape = find(Shape.class, section.getString("shape", idOf(Shape.CIRCLE)), "모양");
                yield new Hit(strike(section, 4), shape, find(Aim.class, section.getString("at", idOf(Aim.BOSS)), "때리는 곳"),
                        Yaml.whole(section, "count", 1, 1, 20), Yaml.number(section, "angle", 90, 10, 360), Yaml.number(section, "width", 3, 0.5, 30), section.getBoolean("back"));
            }
            case PATH -> new Path(strike(section, 2.5), Yaml.number(section, "length", 14, 2, 60), Yaml.whole(section, "points", 5, 2, 20),
                    Yaml.ticks(section, "interval", 0.3, 5), section.getBoolean("hide"));
            case SUMMON -> new Summon(Yaml.text(section, "mob"), Yaml.whole(section, "count", 1, 1, 20), Yaml.whole(section, "max", 8, 1, 50));
            case HUSK -> new Husk(Yaml.text(section, "mob"), Yaml.ticks(section, "stun", 5, 60));
            case BUFF -> {
                // 때리기의 buff와 이름이 같으면, 창에서 종류를 바꿀 때 채워진 값이 때리기에 남는다
                Effect effect = effect(section, "effect");
                if (effect == null) throw new IllegalArgumentException("걸 효과를 적어 주세요 (effect)");
                yield new Buff(effect, section.getString("to", "self").equals("self"));
            }
        };
    }

    private static Strike strike(ConfigurationSection section, double range) {
        ConfigurationSection pool = section.getConfigurationSection("pool");
        Pool left = pool == null ? null : new Pool(Yaml.ticks(pool, "seconds", 5, 120), Yaml.number(pool, "percent", 4, 0, 100));
        return new Strike(Yaml.number(section, "range", range, 0.5, 60), Yaml.ticks(section, "warn", 1, 10), Yaml.number(section, "percent", 15, 0, 500),
                find(DamageKind.class, section.getString("kind", idOf(DamageKind.PHYSICAL)), "피해 종류"), effect(section, "buff"), left);
    }

    private static Effect effect(ConfigurationSection section, String path) {
        String buff = Yaml.optional(section, path);
        return buff == null ? null : new Effect(buff, Yaml.whole(section, "tier", 1, 1, 3), Yaml.ticks(section, "time", 0, 600));
    }

    static String idOf(Enum<?> value) {
        return value.name().toLowerCase(Locale.ROOT);
    }

    static <E extends Enum<E>> E find(Class<E> type, String id, String what) {
        return Arrays.stream(type.getEnumConstants()).filter(value -> idOf(value).equals(id)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("없는 " + what + "입니다: " + (id.isEmpty() ? "(비어 있음)" : id)
                        + ". 쓸 수 있는 것: " + String.join(", ", List.of(type.getEnumConstants()).stream().map(Step::idOf).toList())));
    }
}
