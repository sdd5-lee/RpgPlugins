package org.rpg.rpgMob;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.rpg.rpgMob.api.EffectArea;
import org.rpg.rpgMob.api.FloorMark;
import org.rpg.rpgMob.api.MobView;
import org.rpg.rpgMob.api.RpgMobApi;
import org.rpg.rpgMob.api.SpawnOptions;
import org.rpg.rpgMob.content.DefinitionStore;
import org.rpg.rpgMob.content.MobDef;
import org.rpg.rpgMob.effect.Effects;
import org.rpg.rpgMob.ground.Ground;
import org.rpg.rpgMob.ground.Grounds;
import org.rpg.rpgMob.ground.IdleTracker;
import org.rpg.rpgMob.mob.MobMark;
import org.rpg.rpgMob.mob.MobSpawns;
import org.rpg.rpgMob.reward.ExpService;

import java.util.Set;

/** 다른 플러그인의 요청을 맡은 곳으로 넘긴다. */
record MobApi(DefinitionStore<MobDef> mobs, MobSpawns spawns, ExpService exp, Grounds grounds, IdleTracker idle, Effects effects) implements RpgMobApi {

    @Override
    public MobView getMob(Entity entity) {
        MobMark mark = MobMark.read(entity);
        MobDef def = mark == null ? null : mobs.get(mark.id());
        return def == null ? null : new MobView(mark.id(), mark.level(), def.role().elite(), mark.ground());
    }

    @Override
    public Set<String> getMobIds() {
        return mobs.ids();
    }

    @Override
    public LivingEntity spawn(String id, Location location, int level, SpawnOptions options) {
        return spawns.spawn(id, location, level, options);
    }

    @Override
    public void addExp(Player player, long amount) {
        exp.add(player, amount);
    }

    @Override
    public long getExp(Player player) {
        return exp.exp(player);
    }

    @Override
    public long getNeededExp(Player player) {
        return exp.needed(player);
    }

    @Override
    public String getGround(Location location) {
        Ground ground = grounds.at(location);
        return ground == null ? null : ground.id();
    }

    @Override
    public boolean isIdle(Player player) {
        return idle.isIdle(player);
    }

    @Override
    public Set<String> getSkillNames() {
        return spawns.engine().skills();
    }

    @Override
    public boolean playEffect(LivingEntity caster, String skill, EffectArea area) {
        return spawns.engine().playEffect(caster, skill, area);
    }

    @Override
    public FloorMark markFloor(EffectArea area, Color color) {
        return effects.markFloor(area, color);
    }
}
