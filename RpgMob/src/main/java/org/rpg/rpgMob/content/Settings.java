package org.rpg.rpgMob.content;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgStat.api.DetailStat;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * config.yml. 만든 뒤에는 바뀌지 않는다.
 *
 * @param partyBonus 인원수마다 더하는 %. 없는 인원수는 그보다 적은 쪽의 값을 쓴다
 */
public record Settings(Map<DetailStat, Curve> stats, Map<String, Role> roles, Curve exp, Curve money,
                       double ownerSeconds, double idleSeconds, int maxTotalMobs,
                       LevelGap levelGap, double shareRange, NavigableMap<Integer, Double> partyBonus,
                       boolean dropOnGround, boolean lootMessage, double luckRare, double luckAmount, double luckMoney,
                       boolean expBar, boolean groundTitle) {

    public Settings {
        stats = Collections.unmodifiableMap(new EnumMap<>(stats));
        roles = Collections.unmodifiableMap(new LinkedHashMap<>(roles));
        partyBonus = Collections.unmodifiableNavigableMap(new TreeMap<>(partyBonus));
    }

    /**
     * 레벨 차이에 따라 줄이는 규칙.
     *
     * @param checkMember 받는 사람 자신의 레벨 차이도 보는지
     */
    public record LevelGap(int free, double perLevel, double max, boolean checkMember) {

        /** 줄어드는 비율. 0이면 그대로, 0.8이면 80% 줄어든다. */
        public double cut(int playerLevel, int mobLevel) {
            int over = Math.abs(playerLevel - mobLevel) - free;
            return over <= 0 ? 0 : Math.min(max, over * perLevel) / 100;
        }
    }

    /** 이 인원이 나눌 때 더하는 비율. 0.1이면 10%. */
    public double bonus(int members) {
        Map.Entry<Integer, Double> entry = partyBonus.floorEntry(members);
        return entry == null ? 0 : entry.getValue() / 100;
    }

    /** 잘못된 값은 기본값으로 읽고 {@code problems}에 알린다. */
    public static Settings read(ConfigurationSection config, Consumer<String> problems) {
        Reader root = new Reader(config, "", problems);
        Map<DetailStat, Curve> stats = new EnumMap<>(DetailStat.class);
        Reader statSection = root.section("stats");
        for (String key : statSection.keys()) {
            DetailStat stat = statSection.stat(key);
            if (stat != null) stats.put(stat, statSection.section(key).curve(0, 0));
        }
        if (!stats.containsKey(DetailStat.MAX_HEALTH)) {
            problems.accept("stats에 max-health가 없습니다");
            stats.put(DetailStat.MAX_HEALTH, new Curve(45, 23));
        }

        Map<String, Role> roles = new LinkedHashMap<>();
        Reader roleSection = root.section("roles");
        for (String id : roleSection.keys()) {
            Reader role = roleSection.section(id);
            Reader multipliers = role.section("stats");
            Map<DetailStat, Double> values = new EnumMap<>(DetailStat.class);
            for (String key : multipliers.keys()) {
                DetailStat stat = multipliers.stat(key);
                if (stat != null) values.put(stat, multipliers.number(key, 1, 0));
            }
            roles.put(id, new Role(id, role.text("name", id), role.toggle("elite", false), values, role.number("exp", 1, 0), role.number("money", 1, 0)));
        }
        if (roles.isEmpty()) problems.accept("roles가 비어 있습니다");

        Reader gap = root.section("level-gap");
        Reader party = root.section("party");
        Reader bonusSection = party.section("bonus");
        NavigableMap<Integer, Double> bonus = new TreeMap<>();
        for (String key : bonusSection.keys()) {
            try {
                bonus.put(Integer.parseInt(key), bonusSection.number(key, 0, 0));
            } catch (NumberFormatException e) {
                problems.accept("party.bonus에는 인원수를 적습니다: " + key);
            }
        }
        Reader loot = root.section("loot");
        String delivery = loot.text("delivery", "inventory");
        if (!delivery.equals("inventory") && !delivery.equals("ground")) problems.accept("loot.delivery에는 inventory나 ground를 씁니다: " + delivery);
        Reader luck = root.section("luck");
        return new Settings(stats, roles, root.section("exp").curve(10, 3), root.section("money").curve(5, 1),
                root.number("owner-seconds", 3, 0), root.number("idle-seconds", 180, 1), (int) root.number("max-total-mobs", 150, 0),
                new LevelGap((int) gap.number("free", 10, 0), gap.number("per-level", 10, 0),
                        Math.min(100, gap.number("max", 80, 0)), gap.toggle("check-member-level", true)),
                party.number("share-range", 50, 0), bonus,
                delivery.equals("ground"), loot.toggle("message", true),
                luck.number("rare-chance", 0.5, 0), luck.number("extra-material", 0.3, 0), luck.number("money", 0.2, 0),
                root.toggle("exp-bar", true), root.toggle("ground-title", true));
    }

    /** 한 묶음의 값을 읽는다. 적지 않은 값은 기본값이고, 잘못 적은 값은 알린 뒤 기본값을 쓴다. */
    private record Reader(ConfigurationSection section, String path, Consumer<String> problems) {

        private Set<String> keys() {
            return section == null ? Set.of() : section.getKeys(false);
        }

        private Object get(String key) {
            return section == null ? null : section.get(key);
        }

        private Reader section(String key) {
            Object value = get(key);
            if (value != null && !(value instanceof ConfigurationSection)) problems.accept(path + key + "의 형식이 잘못되었습니다");
            return new Reader(value instanceof ConfigurationSection child ? child : null, path + key + ".", problems);
        }

        private double number(String key, double fallback, double minimum) {
            Object value = get(key);
            if (value == null) return fallback;
            if (value instanceof Number number && number.doubleValue() >= minimum && !Double.isInfinite(number.doubleValue())) return number.doubleValue();
            problems.accept(path + key + "에는 " + minimum + " 이상의 숫자가 필요합니다: " + value);
            return fallback;
        }

        private boolean toggle(String key, boolean fallback) {
            Object value = get(key);
            if (value instanceof Boolean on) return on;
            if (value != null) problems.accept(path + key + "에는 true나 false를 씁니다: " + value);
            return fallback;
        }

        private String text(String key, String fallback) {
            Object value = get(key);
            return value == null ? fallback : String.valueOf(value);
        }

        private DetailStat stat(String key) {
            DetailStat stat = DetailStat.find(key);
            if (stat == null) problems.accept(path + key + ": 없는 스탯입니다");
            return stat;
        }

        private Curve curve(double base, double perLevel) {
            return new Curve(number("base", base, 0), number("per-level", perLevel, 0));
        }
    }
}
