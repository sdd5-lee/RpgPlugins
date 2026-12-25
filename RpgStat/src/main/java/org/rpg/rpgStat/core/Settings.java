package org.rpg.rpgStat.core;

import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.GeneralStat;

import java.util.EnumMap;
import java.util.Map;
import java.util.logging.Logger;

/** config.yml에서 읽은 값. */
public final class Settings {

    private record Growth(double start, double perLevel) {
    }

    public final LevelRules levels;
    public final int adjustAmount;
    public final StatCalculator calculator;
    public final DamageFormula formula;
    public final double sweep;
    public final double pvp;
    public final double minimumDamage;
    public final double buffLimit;
    public final double vanillaMobAttack;
    public final NamespacedKey rpgItemKey;
    public final double weaponAttack;
    public final double armorDefense;
    public final double bowAttack;
    public final double crossbowAttack;
    public final double sharpnessPercent;
    public final double powerPercent;
    public final double protectionPercent;
    public final double strengthPotionPercent;
    public final double weaknessPotionPercent;
    public final boolean buffActionBar;
    public final int controlImmunityTicks;

    private final Map<DetailStat, Growth> playerBase = new EnumMap<>(DetailStat.class);

    public Settings(FileConfiguration config, Logger logger) {
        levels = new LevelRules(Math.max(1, config.getInt("level.max", 99)),
                Math.max(0, config.getInt("level.points-per-level", 5)),
                Math.max(0, config.getInt("level.ascend-points", 20)));
        adjustAmount = Math.max(1, config.getInt("items.adjust-amount", 10));

        ConfigurationSection base = config.getConfigurationSection("player-base");
        if (base != null) {
            for (String key : base.getKeys(false)) {
                DetailStat stat = DetailStat.find(key);
                if (stat == null) logger.warning("player-base에 없는 스탯입니다: " + key);
                else playerBase.put(stat, new Growth(base.getDouble(key + ".start"), base.getDouble(key + ".per-level")));
            }
        }

        Map<GeneralStat, Map<DetailStat, Double>> perPoint = new EnumMap<>(GeneralStat.class);
        for (GeneralStat stat : GeneralStat.values()) {
            perPoint.put(stat, readDetails(config.getConfigurationSection("general-stats." + stat.id()), logger));
        }
        calculator = new StatCalculator(perPoint, readDetails(config.getConfigurationSection("caps"), logger));

        formula = new DamageFormula(config.getDouble("damage.formula-base", 20), config.getDouble("damage.formula-per-level", 5));
        sweep = config.getDouble("damage.sweep", 0.3);
        pvp = config.getDouble("damage.pvp", 0.5);
        minimumDamage = config.getDouble("damage.minimum", 1);
        buffLimit = config.getDouble("damage.buff-limit", 50);
        vanillaMobAttack = config.getDouble("damage.vanilla-mob-attack", 5);

        NamespacedKey key = NamespacedKey.fromString(config.getString("vanilla.rpg-item-key", "rpgitem:id"));
        if (key == null) logger.warning("vanilla.rpg-item-key 형식이 잘못되어 기본값을 씁니다.");
        rpgItemKey = key != null ? key : new NamespacedKey("rpgitem", "id");
        weaponAttack = config.getDouble("vanilla.weapon-attack", 1);
        armorDefense = config.getDouble("vanilla.armor-defense", 0.5);
        bowAttack = config.getDouble("vanilla.bow-attack", 6);
        crossbowAttack = config.getDouble("vanilla.crossbow-attack", 7);
        sharpnessPercent = config.getDouble("vanilla.sharpness-percent", 2);
        powerPercent = config.getDouble("vanilla.power-percent", 2);
        protectionPercent = config.getDouble("vanilla.protection-percent", 1);
        strengthPotionPercent = config.getDouble("vanilla.strength-potion-percent", 10);
        weaknessPotionPercent = config.getDouble("vanilla.weakness-potion-percent", 10);

        buffActionBar = config.getBoolean("buff-action-bar", true);
        controlImmunityTicks = (int) Math.round(config.getDouble("control-immunity", 3) * 20);
    }

    public Map<DetailStat, Double> playerBase(int level) {
        Map<DetailStat, Double> result = new EnumMap<>(DetailStat.class);
        playerBase.forEach((stat, growth) -> result.put(stat, growth.start() + growth.perLevel() * (level - 1)));
        return result;
    }

    private static Map<DetailStat, Double> readDetails(ConfigurationSection section, Logger logger) {
        Map<DetailStat, Double> result = new EnumMap<>(DetailStat.class);
        if (section == null) return result;
        for (String key : section.getKeys(false)) {
            DetailStat stat = DetailStat.find(key);
            if (stat == null) logger.warning(section.getCurrentPath() + "에 없는 스탯입니다: " + key);
            else result.put(stat, section.getDouble(key));
        }
        return result;
    }
}
