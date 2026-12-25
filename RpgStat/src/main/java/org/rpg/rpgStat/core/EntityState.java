package org.rpg.rpgStat.core;

import org.bukkit.Location;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.util.BoundingBox;
import org.rpg.rpgStat.api.MobProfile;
import org.rpg.rpgStat.api.StatModifier;
import org.rpg.rpgStat.api.StatSnapshot;
import org.rpg.rpgStat.buff.ActiveBuff;
import org.rpg.rpgStat.buff.BuffDefinition;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/** 월드에 있는 유저나 몬스터 하나의 상태. */
final class EntityState {

    final Map<String, List<StatModifier>> sources = new LinkedHashMap<>();
    final Map<String, ActiveBuff> buffs = new LinkedHashMap<>();
    /** RPG 몬스터가 아니면 null. */
    MobProfile profile;
    StatSnapshot stats;
    int controlImmuneTicks;
    /** 무적 시간 동안 더 큰 피해의 차이만 넣기 위해 기억하는 마지막 피해. */
    double lastDamage;
    /** RPG 몬스터라서 무적 시간을 없앴으면 true. */
    boolean noInvulnerability;
    /** 무적 시간이 없는 몬스터가 환경 피해를 마지막으로 받은 때. */
    final Map<DamageCause, Integer> environmentHits = new EnumMap<>(DamageCause.class);
    /** 창 돌진으로 대상을 마지막으로 맞힌 때. */
    final Map<UUID, Integer> chargeHits = new HashMap<>();
    /** 보스전 지속 피해를 받지 않는 구역. */
    BoundingBox safeArea;
    Location lastLocation;
    boolean moving;

    List<StatModifier> modifiers() {
        List<StatModifier> result = new ArrayList<>();
        sources.values().forEach(result::addAll);
        for (ActiveBuff buff : buffs.values()) result.addAll(buff.definition().modifiers(buff.tier()));
        return result;
    }

    double sum(Function<BuffDefinition, double[]> values) {
        double total = 0;
        for (ActiveBuff buff : buffs.values()) total += BuffDefinition.at(values.apply(buff.definition()), buff.tier());
        return total;
    }

    boolean isRestricted(BuffDefinition.Restriction restriction) {
        for (ActiveBuff buff : buffs.values()) {
            if (buff.definition().restrictions().contains(restriction)) return true;
        }
        return false;
    }

    double shield() {
        double total = 0;
        for (ActiveBuff buff : buffs.values()) total += buff.shield();
        return total;
    }
}
