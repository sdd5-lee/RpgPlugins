package org.rpg.rpgMob.content;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgStat.api.DetailStat;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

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

    /** @throws IllegalArgumentException 값이 없거나 잘못되면 */
    public static Settings read(ConfigurationSection config) {
        Map<DetailStat, Curve> stats = new EnumMap<>(DetailStat.class);
        ConfigurationSection statSection = Yaml.section(config, "stats");
        for (String key : statSection.getKeys(false)) stats.put(Yaml.stat(key), curve(statSection, key));
        if (!stats.containsKey(DetailStat.MAX_HEALTH)) throw new IllegalArgumentException("stats에 max-health가 없습니다");

        Map<String, Role> roles = new LinkedHashMap<>();
        ConfigurationSection roleSection = Yaml.section(config, "roles");
        for (String id : roleSection.getKeys(false)) {
            ConfigurationSection role = Yaml.section(roleSection, id);
            roles.put(id, new Role(id, role.getString("name", id), role.getBoolean("elite"), Yaml.stats(role.getConfigurationSection("stats")),
                    Yaml.multiplier(role, "exp"), Yaml.multiplier(role, "money")));
        }
        if (roles.isEmpty()) throw new IllegalArgumentException("roles가 비어 있습니다");

        ConfigurationSection gap = Yaml.section(config, "level-gap");
        NavigableMap<Integer, Double> bonus = new TreeMap<>();
        ConfigurationSection bonusSection = config.getConfigurationSection("party.bonus");
        if (bonusSection != null) {
            for (String key : bonusSection.getKeys(false)) {
                try {
                    bonus.put(Integer.parseInt(key), Yaml.number(bonusSection, key, 0));
                } catch (NumberFormatException e) {
                    throw new IllegalArgumentException("party.bonus에는 인원수를 적습니다: " + key);
                }
            }
        }
        String delivery = config.getString("loot.delivery", "inventory");
        if (!delivery.equals("inventory") && !delivery.equals("ground")) {
            throw new IllegalArgumentException("loot.delivery에는 inventory나 ground를 씁니다: " + delivery);
        }
        return new Settings(stats, roles, curve(config, "exp"), curve(config, "money"),
                Yaml.number(config, "owner-seconds", 0), Yaml.number(config, "idle-seconds", 1), (int) Yaml.number(config, "max-total-mobs", 0),
                new LevelGap((int) Yaml.number(gap, "free", 0), Yaml.number(gap, "per-level", 0),
                        Math.min(100, Yaml.number(gap, "max", 0)), gap.getBoolean("check-member-level", true)),
                Yaml.number(config, "party.share-range", 0), bonus,
                delivery.equals("ground"), config.getBoolean("loot.message", true),
                Yaml.number(config, "luck.rare-chance", 0), Yaml.number(config, "luck.extra-material", 0), Yaml.number(config, "luck.money", 0),
                config.getBoolean("exp-bar", true), config.getBoolean("ground-title", true));
    }

    private static Curve curve(ConfigurationSection parent, String key) {
        ConfigurationSection section = Yaml.section(parent, key);
        return new Curve(Yaml.number(section, "base", 0), Yaml.number(section, "per-level", 0));
    }
}
