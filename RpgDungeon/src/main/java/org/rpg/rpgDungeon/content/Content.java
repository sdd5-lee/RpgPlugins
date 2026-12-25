package org.rpg.rpgDungeon.content;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.file.DefinitionStore;
import org.rpg.rpgCore.file.FileSaver;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgStat.api.RpgStatApi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.stream.Stream;

/** 설정 파일에 적힌 모든 내용. 게임 안에서 고친 것도 여기를 거친다. */
public final class Content {

    /** 게임 안에서 새로 만든 보스를 적는 파일. */
    private static final String ADDED_FILE = "added.yml";
    private static final String BOSSES = "bosses";

    private final RpgCoreApi core;
    private final RpgStatApi stats;
    private final Path folder;
    private final Logger logger;
    private final DefinitionStore<Room> rooms;
    private final DefinitionStore<Boss> bosses;
    private final DefinitionStore<Dungeon> dungeons;
    /** 가리키는 쪽이 뒤에 오게 적는다. */
    private final Map<String, DefinitionStore<?>> stores = new LinkedHashMap<>();
    private ConfigFile config;
    private Settings settings;

    public Content(RpgCoreApi core, RpgStatApi stats, FileSaver saver, Path folder, Logger logger) {
        this.core = core;
        this.stats = stats;
        this.folder = folder;
        this.logger = logger;
        rooms = add("방", new DefinitionStore<>(saver, Room::read));
        bosses = add("보스", new DefinitionStore<>(saver, this::readBoss));
        dungeons = add("던전", new DefinitionStore<>(saver, (id, section) -> Dungeon.read(id, section, core, this)));
    }

    /** 없는 효과를 싸우는 중에야 알게 되지 않도록 여기서 거절한다. */
    private Boss readBoss(String id, ConfigurationSection section) {
        Boss boss = Boss.read(id, section, core);
        Set<String> known = stats.getBuffNames().keySet();
        boss.buffs().stream().filter(buff -> !known.contains(buff)).findFirst().ifPresent(buff -> {
            throw new IllegalArgumentException("RpgStat에 없는 효과입니다: " + buff);
        });
        return boss;
    }

    private <T> DefinitionStore<T> add(String kind, DefinitionStore<T> store) {
        stores.put(kind, store);
        return store;
    }

    // ==========================================
    // 조회
    // ==========================================

    public DefinitionStore<Room> rooms() {
        return rooms;
    }

    public DefinitionStore<Boss> bosses() {
        return bosses;
    }

    public DefinitionStore<Dungeon> dungeons() {
        return dungeons;
    }

    /** config.yml. {@link #parse}를 부른 뒤부터 쓸 수 있다. */
    public ConfigFile config() {
        return config;
    }

    public Settings settings() {
        return settings;
    }

    // ==========================================
    // 읽기
    // ==========================================

    /**
     * 파일만 읽는다. 읽을 수 없는 파일이 있으면 전에 읽은 내용을 그대로 둔다.
     * 처음 켤 때는 다른 모듈이 조건과 보상을 모두 등록한 뒤에 {@link #parse}를 부른다.
     */
    public void read() throws IOException {
        DefinitionStore.Files roomFiles = rooms.read(List.of(folder.resolve("rooms.yml")));
        DefinitionStore.Files bossFiles = bosses.read(bossFiles());
        DefinitionStore.Files dungeonFiles = dungeons.read(List.of(folder.resolve("dungeons.yml")));
        rooms.use(roomFiles);
        bosses.use(bossFiles);
        dungeons.use(dungeonFiles);
    }

    private List<Path> bossFiles() throws IOException {
        Path directory = folder.resolve(BOSSES);
        if (!Files.isDirectory(directory)) return List.of();
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(path -> path.getFileName().toString().endsWith(".yml")).sorted().toList();
        }
    }

    /** 내용을 검사하고, 잘못된 것은 잠그고 로그에 남긴다. */
    public void parse() {
        refresh();
        if (config == null) config = core.openConfig(folder.resolve("config.yml"), this::readSettings);
        try {
            config.reload().forEach(problem -> logger.severe("config.yml: " + problem));
        } catch (IllegalArgumentException e) {
            logger.severe(e.getMessage());
            if (settings == null) settings = Settings.read(new MemoryConfiguration());
        }
        stores.forEach((kind, store) -> {
            store.duplicates().forEach(logger::warning);
            store.problems().forEach((id, reason) -> logger.warning(kind + " " + id + "을(를) 읽지 못해 잠갔습니다: " + reason));
        });
    }

    /** 잘못 적혀 있으면 전의 값을 그대로 쓴다. 처음이면 기본값을 쓴다. */
    private Runnable readSettings(ConfigurationSection yaml, Consumer<String> problems) {
        Settings next;
        try {
            next = Settings.read(yaml);
        } catch (IllegalArgumentException e) {
            problems.accept(e.getMessage());
            next = settings != null ? settings : Settings.read(new MemoryConfiguration());
        }
        Settings read = next;
        return () -> settings = read;
    }

    private void refresh() {
        stores.values().forEach(DefinitionStore::parse);
    }

    // ==========================================
    // 게임 안에서 고치기. 규칙에 맞지 않으면 IllegalArgumentException을 던지고 아무것도 바꾸지 않는다.
    // ==========================================

    public void edit(DefinitionStore<?> store, String id, Consumer<ConfigurationSection> change) {
        store.edit(id, change);
        refresh();
    }

    public void add(DefinitionStore<?> store, String id, Consumer<ConfigurationSection> fill) {
        Path file = store == bosses ? folder.resolve(BOSSES).resolve(ADDED_FILE) : folder.resolve(store == rooms ? "rooms.yml" : "dungeons.yml");
        store.add(id, file, fill);
        refresh();
    }

    /** 보이는 이름으로 항목의 이름을 만든다. 영어가 없으면 fallback에 번호를 붙인다. */
    public static String newId(DefinitionStore<?> store, String name, String fallback) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (!base.matches("[a-z].*")) base = fallback;
        String id = base;
        for (int i = 2; store.exists(id); i++) id = base + "_" + i;
        return id;
    }

    /** 다른 항목이 쓰고 있으면 무엇이 쓰는지 알려 주고 거절한다. */
    public void remove(DefinitionStore<?> store, String id) {
        List<String> users = store.without(id, () -> {
            List<String> broken = new ArrayList<>();
            stores.forEach((kind, other) -> other.findBroken().forEach(user -> broken.add(kind + " " + user)));
            return broken;
        });
        if (!users.isEmpty()) throw new IllegalArgumentException("쓰는 곳이 있어 지울 수 없습니다: " + String.join(", ", users));
        store.remove(id);
        refresh();
    }

    // ==========================================
    // 빠진 것 찾기
    // ==========================================

    /** @param mobs RpgMob에 등록된 몬스터 */
    public List<String> findProblems(Set<String> mobs) {
        List<String> result = new ArrayList<>();
        stores.forEach((kind, store) -> {
            result.addAll(store.duplicates());
            store.problems().forEach((id, reason) -> result.add(kind + " " + id + ": " + reason));
        });
        for (Dungeon dungeon : dungeons.all()) {
            String problem = dungeon.problem(this);
            if (problem != null) result.add("던전 " + dungeon.name() + ": " + problem);
            for (Dungeon.Wave wave : dungeon.waves()) addMissingMobs(result, "던전 " + dungeon.name(), wave.mobs(), mobs);
            Room room = dungeon.room() == null ? null : rooms.get(dungeon.room());
            if (room != null) spotsOf(dungeon).stream().filter(spot -> !room.spots().containsKey(spot))
                    .forEach(spot -> result.add("던전 " + dungeon.name() + ": 방 " + room.name() + "에 자리 '" + spot + "'을(를) 정하지 않아 가운데 둘레에 놓습니다."));
        }
        for (Boss boss : bosses.all()) addMissingMobs(result, "보스 " + boss.name(), boss.mobs(), mobs);
        for (Room room : rooms.all()) {
            String missing = room.layout().generated() ? "구역을 정하지 않았습니다" : room.problem() == null ? room.findMapProblem() : null;
            if (missing != null) result.add("방 " + room.name() + ": " + missing + ". 둥근 돌 방을 만들어 씁니다.");
        }
        return result;
    }

    /** @param looks MythicMobs에 있는 이펙트 */
    public List<String> findMissingLooks(Set<String> looks) {
        List<String> result = new ArrayList<>();
        for (Boss boss : bosses.all()) {
            for (String look : boss.looks()) if (!looks.contains(look)) result.add("보스 " + boss.name() + ": MythicMobs에 없는 이펙트입니다: " + look);
        }
        return result;
    }

    private static void addMissingMobs(List<String> result, String where, Iterable<String> used, Set<String> mobs) {
        for (String mob : used) if (!mobs.contains(mob)) result.add(where + ": RpgMob에 없는 몬스터입니다: " + mob);
    }

    /** 이 던전의 기믹과 퍼즐이 방에서 찾는 자리의 이름. */
    private Set<String> spotsOf(Dungeon dungeon) {
        Set<String> result = new LinkedHashSet<>();
        if (dungeon.puzzle() != null) result.add(dungeon.puzzle().spots());
        Boss boss = dungeon.boss() == null ? null : bosses.get(dungeon.boss());
        if (boss != null) boss.gates().forEach(gate -> {
            result.add(gate.gimmick().spots());
            result.add(gate.gimmick().to());
        });
        result.remove(null);
        return result;
    }
}
