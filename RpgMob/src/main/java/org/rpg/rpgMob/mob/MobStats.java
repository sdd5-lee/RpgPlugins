package org.rpg.rpgMob.mob;

import org.bukkit.entity.LivingEntity;
import org.rpg.rpgMob.content.Curve;
import org.rpg.rpgMob.content.DefinitionStore;
import org.rpg.rpgMob.content.MobDef;
import org.rpg.rpgMob.content.Settings;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.MobProfile;
import org.rpg.rpgStat.api.MobStatProvider;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

/** 몬스터의 종류와 레벨로 스탯을 계산해 RpgStat에 알려 준다. */
public final class MobStats implements MobStatProvider {

    private final DefinitionStore<MobDef> mobs;
    private final Supplier<Settings> settings;

    public MobStats(DefinitionStore<MobDef> mobs, Supplier<Settings> settings) {
        this.mobs = mobs;
        this.settings = settings;
    }

    @Override
    public MobProfile getProfile(LivingEntity entity) {
        MobMark mark = MobMark.read(entity);
        MobDef def = mark == null ? null : mobs.get(mark.id());
        if (def == null) return null;
        Map<DetailStat, Double> stats = of(def, mark.level());
        stats.computeIfPresent(DetailStat.MAX_HEALTH, (stat, value) -> value * mark.health());
        return new MobProfile(mark.level(), stats, def.attackKind(), def.immunities());
    }

    public Map<DetailStat, Double> of(MobDef def, int level) {
        Map<DetailStat, Double> stats = new EnumMap<>(DetailStat.class);
        for (Map.Entry<DetailStat, Curve> entry : settings.get().stats().entrySet()) {
            DetailStat stat = entry.getKey();
            stats.put(stat, entry.getValue().at(level) * def.role().stats().getOrDefault(stat, 1.0) * def.stats().getOrDefault(stat, 1.0));
        }
        return stats;
    }
}
