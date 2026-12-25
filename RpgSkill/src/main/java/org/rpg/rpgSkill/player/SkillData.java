package org.rpg.rpgSkill.player;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgStat.api.DamageKind;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 유저 한 명의 스킬. 바뀌면 바로 RpgCore의 저장 공간에 옮겨 적는다. */
final class SkillData {

    record Power(double normal, double critical) {
    }

    private final ConfigurationSection storage;
    /** 배운 스킬과 레벨. 저절로 열린 스킬은 강화했을 때만 들어 있다. 설정에서 사라진 스킬도 남겨 둔다. */
    final Map<String, Integer> levels = new LinkedHashMap<>();
    final String[] slots = new String[SkillService.SLOTS];
    /** 재사용 대기가 끝나는 시각(밀리초). 재접속해도 이어진다. */
    final Map<String, Long> cooldowns = new HashMap<>();

    // ---- 저장하지 않는 값 ----
    /** 지금 쓸 수 있는 스킬. */
    Set<String> usable = Set.of();
    boolean refreshed;
    /** 무기를 들었을 때 계수 100%로 주는 피해. 열쇠가 null이면 물리와 마법 중 높은 쪽이다. */
    final Map<DamageKind, Power> powers = new HashMap<>();
    final Set<String> passiveSources = new HashSet<>();
    int life;

    SkillData(ConfigurationSection storage) {
        this.storage = storage;
        ConfigurationSection rawLevels = storage.getConfigurationSection("skills");
        if (rawLevels != null) {
            for (String id : rawLevels.getKeys(false)) levels.put(id, Math.max(1, rawLevels.getInt(id)));
        }
        List<String> rawSlots = storage.getStringList("slots");
        for (int i = 0; i < Math.min(slots.length, rawSlots.size()); i++) {
            if (!rawSlots.get(i).isEmpty()) slots[i] = rawSlots.get(i);
        }
        ConfigurationSection rawCooldowns = storage.getConfigurationSection("cooldowns");
        if (rawCooldowns != null) {
            for (String id : rawCooldowns.getKeys(false)) cooldowns.put(id, rawCooldowns.getLong(id));
        }
    }

    void store() {
        storage.set("skills", null);
        levels.forEach((id, level) -> storage.set("skills." + id, level));
        storage.set("slots", Arrays.stream(slots).map(id -> id == null ? "" : id).toList());
    }

    void storeCooldowns(long now) {
        cooldowns.values().removeIf(end -> end <= now);
        storage.set("cooldowns", null);
        cooldowns.forEach((id, end) -> storage.set("cooldowns." + id, end));
    }
}
