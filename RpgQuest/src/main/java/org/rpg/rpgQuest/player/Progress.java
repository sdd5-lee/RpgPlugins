package org.rpg.rpgQuest.player;

import org.bukkit.configuration.ConfigurationSection;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 유저 한 명의 진행 상황. 바꾸면 RpgCore의 저장 공간에 바로 적는다. 저장은 부른 쪽이 요청한다. */
public final class Progress {

    /** 이름을 모아 두는 기록. */
    public enum Log {
        /** 끝낸 퀘스트. */
        DONE("done"),
        /** 퀘스트로 연 세계. 처음부터 열린 세계는 들어 있지 않다. */
        WORLDS("worlds"),
        /** 가 본 세계. */
        VISITED("visited"),
        PLACES("places"),
        /** 연 도감 항목. */
        CODEX("codex"),
        /** 단서만 연 도감 항목. 항목을 연 뒤에도 남는다. */
        CLUES("clues"),
        EMBERS("embers"),
        ENDINGS("endings");

        private final String path;

        Log(String path) {
            this.path = path;
        }
    }

    private final ConfigurationSection saved;
    private final Map<Log, Set<String>> logs = new java.util.EnumMap<>(Log.class);
    /** 진행 중인 퀘스트와, 목표마다 센 수. */
    private final Map<String, Map<String, Integer>> active = new LinkedHashMap<>();
    /** 영구 행운을 준 곳과 양. */
    private final Map<String, Integer> luck = new LinkedHashMap<>();
    private String faction;

    public Progress(ConfigurationSection saved) {
        this.saved = saved;
        for (Log log : Log.values()) logs.put(log, new LinkedHashSet<>(saved.getStringList(log.path)));
        // 이름에 점이나 콜론이 들어갈 수 있어 키로 쓰지 않는다
        for (Map<?, ?> raw : saved.getMapList("active")) {
            Map<String, Integer> counts = new LinkedHashMap<>();
            if (raw.get("counts") instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> count && count.get("count") instanceof Number number) counts.put(String.valueOf(count.get("goal")), number.intValue());
                }
            }
            active.put(String.valueOf(raw.get("quest")), counts);
        }
        for (Map<?, ?> raw : saved.getMapList("luck")) {
            if (raw.get("amount") instanceof Number amount) luck.put(String.valueOf(raw.get("source")), amount.intValue());
        }
        faction = saved.getString("faction");
    }

    // ==========================================
    // 기록
    // ==========================================

    public boolean has(Log log, String id) {
        return logs.get(log).contains(id);
    }

    public Set<String> all(Log log) {
        return Collections.unmodifiableSet(logs.get(log));
    }

    /** 이미 있으면 false. */
    public boolean add(Log log, String id) {
        if (!logs.get(log).add(id)) return false;
        write(log);
        return true;
    }

    public boolean remove(Log log, String id) {
        if (!logs.get(log).remove(id)) return false;
        write(log);
        return true;
    }

    public void clear(Log log) {
        logs.get(log).clear();
        write(log);
    }

    private void write(Log log) {
        saved.set(log.path, List.copyOf(logs.get(log)));
    }

    // ==========================================
    // 진행 중인 퀘스트
    // ==========================================

    public Collection<String> active() {
        return List.copyOf(active.keySet());
    }

    public boolean isActive(String quest) {
        return active.containsKey(quest);
    }

    public void start(String quest) {
        active.put(quest, new LinkedHashMap<>());
        writeActive();
    }

    public void stop(String quest) {
        if (active.remove(quest) != null) writeActive();
    }

    public int count(String quest, String goal) {
        return active.getOrDefault(quest, Map.of()).getOrDefault(goal, 0);
    }

    /** 진행 중이 아니면 아무것도 하지 않는다. */
    public void setCount(String quest, String goal, int count) {
        Map<String, Integer> counts = active.get(quest);
        if (counts == null) return;
        counts.put(goal, count);
        writeActive();
    }

    private void writeActive() {
        saved.set("active", active.entrySet().stream().map(entry -> Map.of("quest", entry.getKey(),
                "counts", entry.getValue().entrySet().stream().map(count -> Map.of("goal", count.getKey(), "count", count.getValue())).toList())).toList());
    }

    // ==========================================
    // 종족과 행운
    // ==========================================

    /** 고르지 않았으면 null. */
    public String faction() {
        return faction;
    }

    public void setFaction(String faction) {
        this.faction = faction;
        saved.set("faction", faction);
    }

    public int luck() {
        return luck.values().stream().mapToInt(Integer::intValue).sum();
    }

    public void addLuck(String source, int amount) {
        luck.put(source, amount);
        saved.set("luck", luck.entrySet().stream().map(entry -> Map.of("source", entry.getKey(), "amount", entry.getValue())).toList());
    }
}
