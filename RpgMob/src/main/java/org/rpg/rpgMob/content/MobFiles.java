package org.rpg.rpgMob.content;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgMob.ground.Ground;
import org.rpg.rpgMob.mythic.MobPack;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** config.yml, levels.yml, grounds.yml과 mobs 폴더. 게임 안에서 고치거나 다시 읽으면 바로 적용한다. */
public final class MobFiles {

    /** 게임 안에서 추가한 몬스터를 적는 파일. */
    private static final String ADDED_FILE = "added.yml";

    private final JavaPlugin plugin;
    private final RpgCoreApi core;
    private final Path folder;
    private final Path mobFolder;
    private final Runnable onChange;
    private final DefinitionStore<MobDef> mobs;
    private final DefinitionStore<Ground> grounds;
    private ConfigFile config;
    private ConfigFile levels;
    private Settings settings;
    private ExpTable table;

    /** @param onChange 몬스터의 숫자가 바뀐 뒤에 할 일 */
    public MobFiles(JavaPlugin plugin, RpgCoreApi core, Runnable onChange) {
        this.plugin = plugin;
        this.core = core;
        this.folder = plugin.getDataFolder().toPath();
        this.mobFolder = folder.resolve("mobs");
        this.onChange = onChange;
        this.mobs = new DefinitionStore<>(core::openConfig, (id, section) -> Yaml.mob(id, section, settings), onChange);
        this.grounds = new DefinitionStore<>(core::openConfig, Ground::read, () -> { });
    }

    public Settings settings() {
        return settings;
    }

    public ExpTable table() {
        return table;
    }

    public DefinitionStore<MobDef> mobs() {
        return mobs;
    }

    public DefinitionStore<Ground> grounds() {
        return grounds;
    }

    public ConfigFile config() {
        return config;
    }

    public ConfigFile levels() {
        return levels;
    }

    // ==========================================
    // 읽기
    // ==========================================

    /** @param bundled 기본 몬스터 파일. mobs 폴더가 없을 때만 넣어서, 지운 파일이 다시 생기지 않게 한다 */
    public void install(List<String> bundled) throws IOException {
        for (String name : List.of("config.yml", "levels.yml", "grounds.yml")) MobPack.copy(plugin, name, folder.resolve(name));
        if (Files.isDirectory(mobFolder)) return;
        for (String name : bundled) MobPack.copy(plugin, "mobs/" + name + ".yml", mobFolder.resolve(name + ".yml"));
    }

    /** 플러그인이 켜질 때 읽는다. 잘못된 곳은 로그에 남긴다. */
    public void load() throws IOException {
        config = core.openConfig(folder.resolve("config.yml"), this::readConfig);
        config.load(plugin.getLogger());
        levels = core.openConfig(folder.resolve("levels.yml"), this::readLevels);
        levels.load(plugin.getLogger());
        readDefinitions().forEach(plugin.getLogger()::warning);
    }

    /**
     * 파일을 모두 다시 읽어 적용한다. 형식이 깨진 파일은 전에 읽은 내용을 그대로 쓴다.
     *
     * @return 잘못 적힌 곳
     */
    public List<String> reload() {
        Set<String> problems = new LinkedHashSet<>();
        for (ConfigFile file : List.of(config, levels)) {
            try {
                problems.addAll(file.reload());
            } catch (IllegalArgumentException e) {
                problems.add(e.getMessage() + DefinitionStore.KEPT);
            }
        }
        try {
            problems.addAll(readDefinitions());
        } catch (IOException e) {
            throw new IllegalArgumentException("몬스터 폴더를 읽지 못했습니다: " + e.getMessage(), e);
        }
        onChange.run();
        return List.copyOf(problems);
    }

    private List<String> readDefinitions() throws IOException {
        List<Path> files;
        try (Stream<Path> found = Files.list(mobFolder)) {
            files = found.filter(path -> path.getFileName().toString().endsWith(".yml")).sorted().toList();
        }
        Set<String> problems = new LinkedHashSet<>(mobs.load(files));
        problems.addAll(grounds.load(List.of(folder.resolve("grounds.yml"))));
        return List.copyOf(problems);
    }

    private Runnable readConfig(ConfigurationSection yaml, Consumer<String> problems) {
        Settings next = Settings.read(yaml, problems);
        Set<String> missing = new LinkedHashSet<>();
        for (MobDef def : mobs.all()) if (!next.roles().containsKey(def.role().id())) missing.add(def.role().id());
        for (String role : missing) problems.accept("이 역할을 쓰는 몬스터가 있어서 지울 수 없습니다: " + role);
        return () -> {
            settings = next;
            mobs.refresh();
            onChange.run();
        };
    }

    private Runnable readLevels(ConfigurationSection yaml, Consumer<String> problems) {
        List<String> found = new ArrayList<>();
        ExpTable next = ExpTable.read(yaml, problem -> found.add("levels.yml: " + problem));
        // 표가 중간에 끊기면 유저의 레벨이 더 오르지 않으므로, 켜진 뒤에는 전에 읽은 표를 그대로 쓴다
        if (table != null && !found.isEmpty()) throw new IllegalArgumentException(String.join(", ", found));
        found.forEach(problems);
        return () -> table = next;
    }

    // ==========================================
    // 더하기
    // ==========================================

    public void addMob(String id, Consumer<ConfigurationSection> fill) {
        if (id.contains(".")) throw new IllegalArgumentException("이름에 .이 들어간 몬스터는 등록할 수 없습니다: " + id);
        mobs.add(id, mobFolder.resolve(ADDED_FILE), fill);
    }

    public void addGround(String id, Consumer<ConfigurationSection> fill) {
        grounds.add(id, folder.resolve("grounds.yml"), fill);
    }
}
