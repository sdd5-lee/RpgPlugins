package org.rpg.rpgMob.content;

import org.bukkit.configuration.ConfigurationSection;
import org.rpg.rpgCore.settings.ConfigFile;

import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/** 이름마다 항목이 하나씩 있는 YAML 파일들. 게임 안에서 고치면 검사한 뒤 바로 저장한다. */
public final class DefinitionStore<T> {

    @FunctionalInterface
    public interface Parser<T> {
        /** @throws IllegalArgumentException 잘못된 값이면 */
        T parse(String id, ConfigurationSection section);
    }

    static final String KEPT = " (전에 읽은 내용을 그대로 씁니다)";

    /** @param homes 이름마다 적혀 있는 파일. 잘못 적혀서 빠진 항목도 들어 있다 */
    private record Contents<T>(Map<String, T> values, Map<String, String> homes) {
    }

    private final BiFunction<Path, ConfigFile.Reader, ConfigFile> opener;
    private final Parser<T> parser;
    private final Runnable onChange;
    private final Map<String, ConfigFile> files = new LinkedHashMap<>();
    private Contents<T> contents = new Contents<>(Map.of(), Map.of());
    /** 여러 파일을 읽는 중이면 true. 모두 읽은 뒤에 한 번만 적용한다. */
    private boolean reading;

    /**
     * @param opener   설정 파일을 여는 방법
     * @param onChange 게임 안에서 고친 뒤에 할 일
     */
    public DefinitionStore(BiFunction<Path, ConfigFile.Reader, ConfigFile> opener, Parser<T> parser, Runnable onChange) {
        this.opener = opener;
        this.parser = parser;
        this.onChange = onChange;
    }

    // ==========================================
    // 읽기
    // ==========================================

    /**
     * 모든 파일을 다시 읽는다. 형식이 깨진 파일은 전에 읽은 내용을 그대로 쓴다.
     *
     * @return 잘못 적힌 곳. 그 항목만 빠진다
     */
    public List<String> load(List<Path> paths) {
        Set<String> problems = new LinkedHashSet<>();
        reading = true;
        try {
            Map<String, ConfigFile> next = new LinkedHashMap<>();
            for (Path path : paths) next.put(name(path), files.getOrDefault(name(path), open(path)));
            files.clear();
            files.putAll(next);
            for (ConfigFile file : files.values()) {
                try {
                    file.reload();
                } catch (IllegalArgumentException e) {
                    problems.add(e.getMessage() + KEPT);
                }
            }
        } finally {
            reading = false;
        }
        contents = parse(sources(), (file, problem) -> problems.add(problem));
        return List.copyOf(problems);
    }

    /** 항목을 읽는 데 쓰는 다른 설정이 바뀌었을 때 다시 읽는다. */
    public void refresh() {
        contents = parse(sources(), (file, problem) -> { });
    }

    private static String name(Path path) {
        return path.getFileName().toString();
    }

    private ConfigFile open(Path path) {
        String name = name(path);
        return opener.apply(path, (yaml, problems) -> {
            Map<String, ConfigurationSection> sources = sources();
            sources.put(name, yaml);
            Contents<T> next = parse(sources, (file, problem) -> {
                if (file.equals(name)) problems.accept(problem);
            });
            return () -> {
                if (reading) return;
                contents = next;
                onChange.run();
            };
        });
    }

    private Map<String, ConfigurationSection> sources() {
        Map<String, ConfigurationSection> sources = new LinkedHashMap<>();
        files.forEach((name, file) -> sources.put(name, file.get()));
        return sources;
    }

    private Contents<T> parse(Map<String, ConfigurationSection> sources, BiConsumer<String, String> problems) {
        Map<String, T> values = new LinkedHashMap<>();
        Map<String, String> homes = new LinkedHashMap<>();
        sources.forEach((file, yaml) -> {
            for (String id : yaml.getKeys(false)) {
                String where = file + "의 " + id + ": ";
                if (homes.putIfAbsent(id, file) != null) {
                    problems.accept(file, where + "같은 이름이 다른 파일에 있어 쓰지 않습니다.");
                    continue;
                }
                try {
                    ConfigurationSection section = yaml.getConfigurationSection(id);
                    if (section == null) throw new IllegalArgumentException("항목의 형식이 잘못되었습니다");
                    values.put(id, parser.parse(id, section));
                } catch (IllegalArgumentException e) {
                    problems.accept(file, where + e.getMessage());
                }
            }
        });
        return new Contents<>(values, homes);
    }

    // ==========================================
    // 찾기
    // ==========================================

    /** 없으면 null. */
    public T get(String id) {
        return contents.values().get(id);
    }

    /** @throws IllegalArgumentException 없는 이름이면 */
    public T require(String id) {
        T value = get(id);
        if (value == null) throw new IllegalArgumentException("없는 이름입니다: " + id);
        return value;
    }

    public Collection<T> all() {
        return Collections.unmodifiableCollection(contents.values().values());
    }

    public Set<String> ids() {
        return Collections.unmodifiableSet(contents.values().keySet());
    }

    /** 파일 이름과 내용. 설정 창에서 쓴다. */
    public Map<String, ConfigFile> files() {
        return Collections.unmodifiableMap(files);
    }

    // ==========================================
    // 게임 안에서 고치기
    // ==========================================

    /** 이 항목이 적힌 파일. */
    public ConfigFile home(String id) {
        require(id);
        return files.get(contents.homes().get(id));
    }

    /** 바꾼 결과가 잘못되면 IllegalArgumentException을 던지고 아무것도 바꾸지 않는다. */
    public T edit(String id, Consumer<ConfigurationSection> change) {
        home(id).change(yaml -> {
            ConfigurationSection section = yaml.getConfigurationSection(id);
            if (section == null) throw new IllegalArgumentException("파일에서 지워진 항목입니다: " + id);
            change.accept(section);
        });
        return require(id);
    }

    /** @param path 새 항목을 적을 파일. 없으면 만든다 */
    public void add(String id, Path path, Consumer<ConfigurationSection> fill) {
        // 잘못 적혀 있어서 빠진 항목도 덮어쓰지 않는다
        if (contents.homes().containsKey(id)) throw new IllegalArgumentException("이미 있는 이름입니다: " + id);
        ConfigFile file = files.get(name(path));
        if (file == null) file = open(path);
        ConfigFile home = file;
        home.change(yaml -> {
            if (yaml.contains(id)) throw new IllegalArgumentException("이미 있는 이름입니다: " + id);
            fill.accept(yaml.createSection(id));
        });
        files.put(name(path), home);
    }

    public void remove(String id) {
        home(id).change(yaml -> yaml.set(id, null));
    }
}
