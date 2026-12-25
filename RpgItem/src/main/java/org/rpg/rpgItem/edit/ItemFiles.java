package org.rpg.rpgItem.edit;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgItem.content.Content;
import org.rpg.rpgItem.content.ContentLoader;
import org.rpg.rpgItem.craft.CustomMaterials;
import org.rpg.rpgItem.craft.RecipeBook;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * 장비, 능력, 재료, 룬의 설정 파일. 서로의 이름을 쓰므로 하나만 바뀌어도 전체를 다시 만든다.
 * 다른 곳에서 쓰는 것을 지우는 것처럼 새 문제가 생기는 변경은 거절한다.
 */
public final class ItemFiles {

    public static final String CONFIG = "config.yml";
    public static final String OPTIONS = "options.yml";
    public static final String EFFECTS = "effects.yml";
    public static final String MATERIALS = "materials.yml";
    public static final String RUNES = "runes.yml";
    private static final List<String> NAMES = List.of(CONFIG, OPTIONS, EFFECTS, MATERIALS, RUNES);

    private final RpgCoreApi core;
    private final Path folder;
    private final Logger logger;
    private final Supplier<Map<String, String>> buffNames;
    private final CustomMaterials customMaterials;
    private final EquipmentEditor editor;
    private final RecipeBook book;
    private final Consumer<Content> apply;
    private final Map<String, ConfigFile> files = new LinkedHashMap<>();
    /** equipment 폴더의 파일. 게임에서 고친 장비는 custom-equipment.yml에 저장하므로 여기서는 읽기만 한다. */
    private Map<String, ConfigurationSection> equipment = Map.of();
    /** 여러 파일을 읽는 중이면 true. 모두 읽은 뒤에 한 번만 적용한다. */
    private boolean reading;

    /**
     * @param buffNames RpgStat 효과의 이름과 표시 이름
     * @param apply     새 내용을 서버에 적용한다
     */
    public ItemFiles(RpgCoreApi core, Path folder, Logger logger, Supplier<Map<String, String>> buffNames, CustomMaterials customMaterials,
                     EquipmentEditor editor, RecipeBook book, Consumer<Content> apply) {
        this.core = core;
        this.folder = folder;
        this.logger = logger;
        this.buffNames = buffNames;
        this.customMaterials = customMaterials;
        this.editor = editor;
        this.book = book;
        this.apply = apply;
    }

    /** 이 클래스의 상수에 있는 파일. */
    public ConfigFile file(String name) {
        return files.get(name);
    }

    /**
     * 모두 다시 읽어 적용한다. 잘못된 항목은 빼고 로그에 남긴다.
     *
     * @return 잘못 적힌 곳
     * @throws IllegalArgumentException 없거나 읽을 수 없는 파일이 있으면. 이때는 이전 설정을 계속 쓴다
     */
    public List<String> reload() {
        // 하나라도 깨졌으면 일부만 새로 읽지 않도록 모두 먼저 확인한다
        for (String name : NAMES) {
            // 없는 파일은 빈 파일로 읽혀서, 그대로 두면 능력이나 재료가 모두 사라진다
            if (Files.notExists(folder.resolve(name))) throw new IllegalArgumentException("설정 파일이 없습니다: " + name);
            core.openConfig(folder.resolve(name), (yaml, problems) -> () -> { }).reload();
        }
        try {
            Map<String, ConfigurationSection> nextEquipment = readEquipment();
            customMaterials.load();
            editor.load();
            book.load();
            equipment = nextEquipment;
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalArgumentException("설정 파일을 읽지 못했습니다: " + e.getMessage(), e);
        }
        reading = true;
        try {
            for (String name : NAMES) files.computeIfAbsent(name, this::open).reload();
        } finally {
            reading = false;
        }
        Loaded loaded = read(null, null);
        for (String problem : loaded.problems()) logger.warning(problem + ". 이 항목은 쓰지 않습니다.");
        apply.accept(loaded.content());
        return List.copyOf(loaded.problems());
    }

    private ConfigFile open(String name) {
        return core.openConfig(folder.resolve(name), (yaml, problems) -> check(name, yaml, problems));
    }

    private Map<String, ConfigurationSection> readEquipment() throws IOException, InvalidConfigurationException {
        Map<String, ConfigurationSection> result = new LinkedHashMap<>();
        List<Path> paths;
        try (Stream<Path> found = Files.walk(folder.resolve("equipment"))) {
            paths = found.filter(path -> Files.isRegularFile(path) && path.toString().endsWith(".yml")).sorted().toList();
        }
        for (Path path : paths) {
            String name = folder.relativize(path).toString();
            YamlConfiguration yaml = new YamlConfiguration();
            try {
                yaml.loadFromString(Files.readString(path, StandardCharsets.UTF_8));
            } catch (InvalidConfigurationException e) {
                throw new InvalidConfigurationException(name + ": " + e.getMessage(), e);
            }
            result.put(name, yaml);
        }
        return result;
    }

    /** 고친 내용으로 전체를 만들어 보고, 지금은 없는 문제가 생기면 알린다. */
    private Runnable check(String name, ConfigurationSection yaml, Consumer<String> problems) {
        if (reading) return () -> { };
        Set<String> before = read(null, null).problems();
        Loaded next = read(name, yaml);
        for (String problem : next.problems()) if (!before.contains(problem)) problems.accept(problem);
        return () -> apply.accept(next.content());
    }

    private record Loaded(Content content, Set<String> problems) {
    }

    /** 지금 읽은 파일들로 만든다. {@code name}의 내용만 {@code yaml}로 바꾼다. */
    private Loaded read(String name, ConfigurationSection yaml) {
        Map<String, ConfigurationSection> now = new LinkedHashMap<>();
        files.forEach((file, content) -> now.put(file, content.get()));
        if (name != null) now.put(name, yaml);
        ContentLoader loader = new ContentLoader(buffNames.get());
        Content content = loader.load(new ContentLoader.Sources(now.get(CONFIG), now.get(OPTIONS), now.get(EFFECTS), now.get(MATERIALS),
                now.get(RUNES), equipment, customMaterials.materials(), editor.edited()));
        Set<String> problems = new LinkedHashSet<>(loader.problems());
        problems.addAll(book.problems(content));
        return new Loaded(content, problems);
    }
}
