package org.rpg.rpgQuest.content;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.MemoryConfiguration;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.file.DefinitionStore;
import org.rpg.rpgCore.file.FileSaver;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgCore.settings.Sections;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.Stream;

/** 설정 파일에 적힌 모든 내용. 게임 안에서 고친 것도 여기를 거친다. */
public final class Content {

    /** 게임 안에서 새로 만든 퀘스트와 도감 항목을 적는 파일. */
    private static final String ADDED_FILE = "added.yml";

    private final RpgCoreApi core;
    private final Path folder;
    private final Logger logger;
    private final Names names;
    private final DefinitionStore<Place> places;
    private final DefinitionStore<RpgWorld> worlds;
    private final DefinitionStore<Portal> portals;
    private final DefinitionStore<Faction> factions;
    private final DefinitionStore<Npc> npcs;
    private final DefinitionStore<CodexGroup> groups;
    private final DefinitionStore<CodexEntry> entries;
    private final DefinitionStore<Quest> quests;
    /** 가리키는 쪽이 뒤에 오게 적는다. 뒤의 것을 검사할 때 앞의 이름을 화면 문구에 쓴다. */
    private final Map<String, DefinitionStore<?>> stores = new LinkedHashMap<>();
    private ConfigFile config;
    private Settings settings;

    public Content(RpgCoreApi core, FileSaver saver, Path folder, Logger logger) {
        this.core = core;
        this.folder = folder;
        this.logger = logger;
        this.names = new Names(core, this);
        Parsers parsers = new Parsers(core, this);
        places = add("장소", new DefinitionStore<>(saver, parsers::place));
        worlds = add("세계", new DefinitionStore<>(saver, parsers::world));
        factions = add("종족", new DefinitionStore<>(saver, parsers::faction));
        npcs = add("인물", new DefinitionStore<>(saver, parsers::npc));
        groups = add("도감 묶음", new DefinitionStore<>(saver, parsers::group));
        entries = add("도감 항목", new DefinitionStore<>(saver, parsers::entry));
        portals = add("포털", new DefinitionStore<>(saver, parsers::portal));
        quests = add("퀘스트", new DefinitionStore<>(saver, parsers::quest));
    }

    private <T> DefinitionStore<T> add(String kind, DefinitionStore<T> store) {
        stores.put(kind, store);
        return store;
    }

    // ==========================================
    // 조회
    // ==========================================

    public DefinitionStore<Place> places() {
        return places;
    }

    public DefinitionStore<RpgWorld> worlds() {
        return worlds;
    }

    public DefinitionStore<Portal> portals() {
        return portals;
    }

    public DefinitionStore<Faction> factions() {
        return factions;
    }

    public DefinitionStore<Npc> npcs() {
        return npcs;
    }

    public DefinitionStore<CodexGroup> groups() {
        return groups;
    }

    public DefinitionStore<CodexEntry> entries() {
        return entries;
    }

    public DefinitionStore<Quest> quests() {
        return quests;
    }

    /** config.yml. {@link #parse}를 부른 뒤부터 쓸 수 있다. */
    public ConfigFile config() {
        return config;
    }

    public Settings settings() {
        return settings;
    }

    public Names names() {
        return names;
    }

    /** 그 위치가 들어 있는 세계. 없으면 null. */
    public RpgWorld worldAt(Location location) {
        for (RpgWorld world : worlds.all()) for (Area area : world.areas()) if (area.contains(location)) return world;
        return null;
    }

    public RpgWorld worldAt(Spot spot) {
        Location location = spot.toLocation();
        return location == null ? null : worldAt(location);
    }

    public List<RpgWorld> emberWorlds() {
        return worlds.all().stream().filter(RpgWorld::ember).toList();
    }

    /** 불씨가 있는 세계의 이름. 잘못 적혀서 잠긴 세계도 세어야, 불씨를 덜 끄고 결말 2를 보는 일이 없다. */
    public Set<String> emberIds() {
        Set<String> result = new HashSet<>();
        for (String id : worlds.ids()) {
            ConfigurationSection world = worlds.raw(id);
            if (world != null && world.getBoolean("ember")) result.add(id);
        }
        return result;
    }

    public List<CodexEntry> entriesOf(String group) {
        return entries.all().stream().filter(entry -> entry.group().equals(group)).toList();
    }

    // ==========================================
    // 읽기
    // ==========================================

    /**
     * 파일만 읽는다. 읽을 수 없는 파일이 있으면 전에 읽은 내용을 그대로 둔다.
     * 처음 켤 때는 다른 모듈이 조건과 보상을 모두 등록한 뒤에 {@link #parse}를 부른다.
     */
    public void read() throws IOException {
        List<Runnable> apply = new ArrayList<>();
        prepare(places, List.of(file("places.yml")), apply);
        prepare(worlds, List.of(file("worlds.yml")), apply);
        prepare(portals, List.of(file("portals.yml")), apply);
        prepare(factions, List.of(file("factions.yml")), apply);
        prepare(npcs, List.of(file("npcs.yml")), apply);
        prepare(groups, List.of(file("codex-groups.yml")), apply);
        prepare(entries, filesIn("codex"), apply);
        prepare(quests, filesIn("quests"), apply);
        apply.forEach(Runnable::run);
    }

    private static <T> void prepare(DefinitionStore<T> store, List<Path> paths, List<Runnable> apply) throws IOException {
        DefinitionStore.Files files = store.read(paths);
        apply.add(() -> store.use(files));
    }

    private List<Path> filesIn(String name) throws IOException {
        Path directory = file(name);
        if (!Files.isDirectory(directory)) return List.of();
        try (Stream<Path> files = Files.list(directory)) {
            return files.filter(path -> path.getFileName().toString().endsWith(".yml")).sorted().toList();
        }
    }

    /** 내용을 검사하고, 잘못된 것은 잠그고 로그에 남긴다. */
    public void parse() {
        refresh();
        if (config == null) config = core.openConfig(file("config.yml"), this::readSettings);
        try {
            config.reload().forEach(problem -> logger.severe("config.yml: " + problem));
        } catch (IllegalArgumentException e) {
            logger.severe(e.getMessage());
            if (settings == null) settings = Settings.read(new MemoryConfiguration(), core, names::rewards);
        }
        stores.forEach((kind, store) -> {
            store.duplicates().forEach(logger::warning);
            store.problems().forEach((id, reason) -> logger.warning(kind + " " + id + "을(를) 읽지 못해 잠갔습니다: " + reason));
        });
    }

    /** 갈 곳을 warp 하나로 적던 때의 설정을 warps 목록으로 바꾼다. */
    public void moveOldWarps() {
        for (Npc npc : npcs.all()) {
            ConfigurationSection old = npcs.raw(npc.id()).getConfigurationSection("warp");
            if (old == null) continue;
            try {
                edit(npcs, npc.id(), section -> {
                    section.set("warps", List.of(Map.of("name", "이동", "at", Sections.toMap(old))));
                    section.set("warp", null);
                });
            } catch (IllegalArgumentException e) {
                logger.warning("인물 " + npc.id() + "의 warp를 warps로 옮기지 못했습니다: " + e.getMessage());
            }
        }
    }

    /** 잘못 적혀 있으면 전의 값을 그대로 쓴다. 처음이면 기본값을 쓴다. */
    private Runnable readSettings(ConfigurationSection yaml, Consumer<String> problems) {
        Settings next;
        try {
            next = Settings.read(yaml, core, names::rewards);
        } catch (IllegalArgumentException e) {
            problems.accept(e.getMessage());
            next = settings != null ? settings : Settings.read(new MemoryConfiguration(), core, names::rewards);
        }
        Settings read = next;
        return () -> settings = read;
    }

    private void refresh() {
        stores.values().forEach(DefinitionStore::parse);
    }

    private Path file(String name) {
        return folder.resolve(name);
    }

    // ==========================================
    // 게임 안에서 고치기. 규칙에 맞지 않으면 IllegalArgumentException을 던지고 아무것도 바꾸지 않는다.
    // ==========================================

    /** 고친 뒤에 다시 모두 검사해서, 이 이름을 문구에 쓰던 다른 항목도 새 이름으로 바꾼다. */
    public void edit(DefinitionStore<?> store, String id, Consumer<ConfigurationSection> change) {
        store.edit(id, change);
        refresh();
    }

    public void add(DefinitionStore<?> store, String id, Consumer<ConfigurationSection> fill) {
        store.add(id, fileFor(store), fill);
        refresh();
    }

    private Path fileFor(DefinitionStore<?> store) {
        if (store == places) return file("places.yml");
        if (store == worlds) return file("worlds.yml");
        if (store == portals) return file("portals.yml");
        if (store == factions) return file("factions.yml");
        if (store == npcs) return file("npcs.yml");
        if (store == groups) return file("codex-groups.yml");
        return file(store == entries ? "codex" : "quests").resolve(ADDED_FILE);
    }

    /** 다른 항목이 쓰고 있으면 무엇이 쓰는지 알려 주고 거절한다. 퀘스트는 앞뒤를 이어 준 뒤에 지운다. */
    public void remove(DefinitionStore<?> store, String id) {
        List<String> users = store.without(id, () -> {
            List<String> broken = new ArrayList<>();
            stores.forEach((kind, other) -> other.findBroken().forEach(user -> {
                if (store != quests || other != quests || !after(user).contains(id)) broken.add(kind + " " + user);
            }));
            return broken;
        });
        if (!users.isEmpty()) throw new IllegalArgumentException("쓰는 곳이 있어 지울 수 없습니다: " + String.join(", ", users));
        if (store == quests) {
            List<String> before = after(id);
            for (String next : List.copyOf(quests.ids())) {
                if (after(next).contains(id)) quests.edit(next, section -> replacePrevious(section, id, before));
            }
        }
        store.remove(id);
        refresh();
    }

    /** 보이는 이름으로 겹치지 않는 항목 이름을 만든다. */
    public static String newId(DefinitionStore<?> store, String name, String fallback) {
        String base = Names.plain(name).strip().replaceAll("\\s+", "_").replaceAll("[^\\p{L}\\p{N}_-]", "");
        if (!base.matches(".*[\\p{L}\\p{N}].*") || Quest.RESERVED.contains(base)) base = fallback;
        String id = base;
        for (int number = 2; store.exists(id); number++) id = base + "_" + number;
        return id;
    }

    // ==========================================
    // 연계 퀘스트
    // ==========================================

    /** 바로 앞 퀘스트. */
    public List<String> after(String quest) {
        ConfigurationSection section = quests.exists(quest) ? quests.raw(quest) : null;
        return section == null ? List.of() : section.getStringList("after");
    }

    /** 바로 다음에 이어지는 퀘스트. */
    public List<String> nextIds(String quest) {
        return quests.ids().stream().filter(next -> after(next).contains(quest)).toList();
    }

    public List<Quest> nextQuests(String quest) {
        return quests.all().stream().filter(next -> next.after().contains(quest)).toList();
    }

    /** 이어지는 순서대로. 목록에서 연계 퀘스트가 붙어 나오게 한다. */
    public List<String> questsInOrder() {
        Set<String> result = new LinkedHashSet<>();
        for (String id : quests.ids()) {
            if (after(id).stream().noneMatch(quests::exists)) addWithNext(id, result);
        }
        result.addAll(quests.ids()); // 원을 그리게 적힌 것은 시작이 없어서 빠진다
        return List.copyOf(result);
    }

    private void addWithNext(String id, Set<String> result) {
        if (!result.containsAll(after(id)) || !result.add(id)) return;
        nextIds(id).forEach(next -> addWithNext(next, result));
    }

    /** 앞 퀘스트를 거슬러 올라가면 그 퀘스트가 나오는지. 자기 자신도 true. */
    boolean comesAfter(String quest, String earlier) {
        List<String> left = new ArrayList<>(List.of(quest));
        Set<String> seen = new HashSet<>();
        while (!left.isEmpty()) {
            String id = left.removeLast();
            if (id.equals(earlier)) return true;
            if (seen.add(id)) left.addAll(after(id));
        }
        return false;
    }

    /** 앞 퀘스트로 이을 수 있는 퀘스트. 뒤에 있는 것을 이으면 원이 되므로 뺀다. */
    public List<String> canPrecede(String quest) {
        return quests.ids().stream().filter(other -> !after(quest).contains(other) && !comesAfter(other, quest)).toList();
    }

    /** 다음 퀘스트로 이을 수 있는 퀘스트. */
    public List<String> canFollow(String quest) {
        return quests.ids().stream().filter(other -> !after(other).contains(quest) && !comesAfter(quest, other)).toList();
    }

    public void link(String before, String next) {
        edit(quests, next, section -> {
            List<String> after = new ArrayList<>(section.getStringList("after"));
            if (after.contains(before)) throw new IllegalArgumentException("이미 이어져 있습니다.");
            after.add(before);
            section.set("after", after);
        });
    }

    public void unlink(String before, String next) {
        edit(quests, next, section -> replacePrevious(section, before, List.of()));
    }

    private static void replacePrevious(ConfigurationSection section, String previous, List<String> replacement) {
        Set<String> joined = new LinkedHashSet<>();
        for (String id : section.getStringList("after")) joined.addAll(id.equals(previous) ? replacement : List.of(id));
        section.set("after", joined.isEmpty() ? null : List.copyOf(joined));
    }

    /**
     * 새 퀘스트.
     *
     * @param before 앞 퀘스트. 종류와 레벨, 주는 인물을 이어받는다. 없으면 null
     * @param giver  주는 인물. null이면 앞 퀘스트에서 정한다
     * @return 만든 퀘스트의 이름
     */
    public String createQuest(String name, String before, String giver) {
        String id = newId(quests, name, "quest");
        Quest previous = before == null ? null : quests.get(before);
        add(quests, id, section -> {
            section.set("name", name);
            section.set("kind", (previous == null ? Quest.Kind.SIDE : previous.kind()).id());
            section.set("level", previous == null ? 1 : previous.level());
            if (before != null) section.set("after", List.of(before));
            String from = giver != null || previous == null ? giver : previous.turnIn() != null ? previous.turnIn() : previous.giver();
            section.set("giver", from == null ? Quest.MENU : from);
        });
        return id;
    }

    // ==========================================
    // 빠진 것 찾기
    // ==========================================

    /** @param mobs 등록된 몬스터. 알 수 없으면 비어 있다 */
    public List<String> findProblems(Set<String> mobs) {
        List<String> result = new ArrayList<>();
        stores.forEach((kind, store) -> {
            result.addAll(store.duplicates());
            store.problems().forEach((id, reason) -> result.add(kind + " " + id + ": " + reason));
        });
        for (Quest quest : quests.all()) {
            if (quest.objectives().isEmpty()) result.add("퀘스트 " + quest.id() + ": 목표가 없어서 받자마자 끝낼 수 있습니다.");
            if (quest.after().stream().anyMatch(previous -> quests.get(previous) == null)) result.add("퀘스트 " + quest.id() + ": 앞 퀘스트가 잠겨 있어 받을 수 없습니다.");
            for (Objective objective : quest.objectives()) {
                if (!(objective instanceof Objective.Kill kill) || mobs.isEmpty()) continue;
                for (String mob : kill.mobs()) if (!mobs.contains(mob)) result.add("퀘스트 " + quest.id() + ": 없는 몬스터입니다: " + mob);
            }
        }
        if (!mobs.isEmpty()) {
            addMissing(result, "도감에는 있지만 RpgMob에 없는 몬스터", entries.all().stream()
                    .filter(entry -> entry.trigger() == CodexEntry.Trigger.MOB && !mobs.contains(entry.target())).map(CodexEntry::name).toList());
        }
        addMissing(result, "위치를 정하지 않은 장소", places.all().stream().filter(place -> place.at() == null).map(Place::name).toList());
        addMissing(result, "세우지 않은 인물", npcs.all().stream().filter(npc -> npc.at() == null).map(Npc::name).toList());
        addMissing(result, "위치를 정하지 않은 포털", portals.all().stream().filter(portal -> portal.at() == null).map(Portal::id).toList());
        addMissing(result, "구역을 정하지 않은 세계", worlds.all().stream().filter(world -> world.areas().isEmpty()).map(RpgWorld::name).toList());
        addMissing(result, "도착 지점을 정하지 않은 세계", worlds.all().stream().filter(world -> world.arrival() == null).map(RpgWorld::name).toList());
        addMissing(result, "서버에 없는 월드(맵 파일을 넣었는지 확인해 주세요)", usedWorlds().filter(name -> Bukkit.getWorld(name) == null).toList());
        return result;
    }

    /** 세계, 장소, 포털, 인물이 서 있는 곳과 보내 줄 곳에 적힌 월드 이름. */
    private Stream<String> usedWorlds() {
        Stream<Spot> spots = Stream.of(worlds.all().stream().map(RpgWorld::arrival), places.all().stream().map(Place::at), portals.all().stream().map(Portal::at),
                        npcs.all().stream().flatMap(npc -> npc.warps().stream()).map(Warp::at), npcs.all().stream().map(Npc::at))
                .flatMap(Function.identity()).filter(Objects::nonNull);
        Stream<Area> areas = worlds.all().stream().flatMap(world -> world.areas().stream());
        return Stream.concat(spots.map(Spot::world), areas.map(Area::world)).distinct();
    }

    private static void addMissing(List<String> result, String what, List<String> names) {
        if (!names.isEmpty()) result.add(what + ": " + String.join(", ", names));
    }

    static <T> String nameOr(T value, Function<T, String> name, String fallback) {
        return value == null ? fallback : name.apply(value);
    }
}
