package org.rpg.rpgCore.file;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 이름마다 항목이 하나씩 있는 YAML 파일들. 게임 안에서 고치면 검사한 뒤 바로 저장한다.
 *
 * <p>항목끼리 서로 가리킬 수 있도록 파일을 읽는 일({@link #read}, {@link #use})과 내용을 검사하는 일({@link #parse})을 나눴다.
 * 여러 묶음을 모두 읽은 뒤에 검사하면, 검사할 때 {@link #exists}로 다른 묶음의 이름을 확인할 수 있다.
 */
public final class DefinitionStore<T> {

    /** 이보다 짧은 줄은 저장할 때 나누지 않는다. */
    private static final int LINE_WIDTH = 1000;

    @FunctionalInterface
    public interface Parser<T> {
        /** @throws IllegalArgumentException 잘못된 값이면 */
        T parse(String id, ConfigurationSection section);
    }

    /** 읽기만 하고 아직 쓰지 않는 파일들. */
    public static final class Files {
        private final Map<Path, YamlConfiguration> files = new LinkedHashMap<>();
        /** 마지막으로 읽거나 저장한 글자. 그 뒤에 파일을 직접 고쳤는지 볼 때 쓴다. */
        private final Map<Path, String> texts = new LinkedHashMap<>();
        private final Map<String, Path> homes = new LinkedHashMap<>();
        private final List<String> duplicates = new ArrayList<>();
    }

    private final FileSaver saver;
    private final Parser<T> parser;
    private Files files = new Files();
    private Map<String, T> values = new LinkedHashMap<>();
    private Map<String, String> problems = new LinkedHashMap<>();

    public DefinitionStore(FileSaver saver, Parser<T> parser) {
        this.saver = saver;
        this.parser = parser;
    }

    // ==========================================
    // 읽기
    // ==========================================

    /** @throws IOException 읽을 수 없는 파일이 하나라도 있으면 */
    public Files read(List<Path> paths) throws IOException {
        Files next = new Files();
        for (Path path : paths) {
            String text = saver.read(path);
            YamlConfiguration yaml = parseText(path, text);
            next.files.put(path, yaml);
            next.texts.put(path, text);
            for (String id : yaml.getKeys(false)) {
                if (next.homes.putIfAbsent(id, path) != null) next.duplicates.add(path.getFileName() + "의 " + id + ": 같은 이름이 다른 파일에 있어 쓰지 않습니다.");
            }
        }
        return next;
    }

    /** 읽은 파일로 바꾼다. 이어서 {@link #parse}를 불러야 값이 바뀐다. */
    public void use(Files next) {
        files = next;
    }

    /** 모든 항목을 검사한다. 잘못된 항목은 {@link #problems}에 남기고 뺀다. */
    public void parse() {
        Map<String, T> nextValues = new LinkedHashMap<>();
        Map<String, String> nextProblems = new LinkedHashMap<>();
        files.homes.forEach((id, path) -> {
            try {
                nextValues.put(id, parse(id, files.files.get(path)));
            } catch (IllegalArgumentException e) {
                nextProblems.put(id, e.getMessage());
            }
        });
        values = nextValues;
        problems = nextProblems;
    }

    private static YamlConfiguration parseText(Path path, String text) throws IOException {
        YamlConfiguration yaml = newYaml();
        try {
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException e) {
            throw new IOException("YAML 형식이 잘못되었습니다: " + path, e);
        }
        return yaml;
    }

    private static YamlConfiguration newYaml() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().width(LINE_WIDTH);
        return yaml;
    }

    private T parse(String id, YamlConfiguration yaml) {
        ConfigurationSection section = yaml.getConfigurationSection(id);
        if (section == null) throw new IllegalArgumentException("항목의 형식이 잘못되었습니다");
        return parser.parse(id, section);
    }

    // ==========================================
    // 조회
    // ==========================================

    /** 파일에 적힌 이름인지. 검사에서 빠진 항목도 있는 것으로 본다. */
    public boolean exists(String id) {
        return files.homes.containsKey(id);
    }

    /** 없거나 검사에서 빠졌으면 null. */
    public T get(String id) {
        return values.get(id);
    }

    public Collection<T> all() {
        return Collections.unmodifiableCollection(values.values());
    }

    /** 파일에 적힌 모든 이름. 검사에서 빠진 항목도 들어 있다. */
    public Set<String> ids() {
        return Collections.unmodifiableSet(files.homes.keySet());
    }

    /** 검사에서 빠진 항목과 이유. */
    public Map<String, String> problems() {
        return Collections.unmodifiableMap(problems);
    }

    /** 여러 파일에 겹쳐 적은 이름의 안내. */
    public List<String> duplicates() {
        return Collections.unmodifiableList(files.duplicates);
    }

    /** 파일에 적힌 그대로의 내용. 바꾸려면 {@link #edit}을 쓴다. 형식이 잘못된 항목이면 null. */
    public ConfigurationSection raw(String id) {
        requireExists(id);
        return files.files.get(files.homes.get(id)).getConfigurationSection(id);
    }

    public Path fileOf(String id) {
        requireExists(id);
        return files.homes.get(id);
    }

    /** 이 항목이 없다고 치고 확인한다. 지워도 되는지 볼 때 쓴다. */
    public <R> R without(String id, Supplier<R> check) {
        requireExists(id);
        Map<String, Path> before = files.homes;
        Map<String, Path> after = new LinkedHashMap<>(before);
        after.remove(id);
        Files current = files;
        Files copy = new Files();
        copy.files.putAll(current.files);
        copy.homes.putAll(after);
        files = copy;
        try {
            return check.get();
        } finally {
            files = current;
        }
    }

    /** 지금은 쓸 수 있지만 다시 검사하면 빠질 항목. */
    public List<String> findBroken() {
        List<String> result = new ArrayList<>();
        for (String id : values.keySet()) {
            if (!exists(id)) continue;
            try {
                parse(id, files.files.get(files.homes.get(id)));
            } catch (IllegalArgumentException e) {
                result.add(id);
            }
        }
        return result;
    }

    // ==========================================
    // 게임 안에서 고치기
    // ==========================================

    /**
     * 바꾼 결과가 잘못되면 IllegalArgumentException을 던지고 아무것도 바꾸지 않는다.
     * 전부터 잘못 적혀 있던 항목은 여러 곳을 하나씩 고칠 수 있게, 아직 잘못된 곳이 남아 있어도 저장한다.
     */
    public void edit(String id, Consumer<ConfigurationSection> change) {
        requireExists(id);
        change(id, files.homes.get(id), yaml -> {
            ConfigurationSection section = yaml.getConfigurationSection(id);
            if (section == null) throw new IllegalArgumentException("항목의 형식이 잘못되었습니다. 파일을 먼저 고쳐 주세요: " + id);
            change.accept(section);
        });
    }

    /** @param path 새 항목을 적을 파일. 없으면 만든다 */
    public void add(String id, Path path, Consumer<ConfigurationSection> fill) {
        // 잘못 적혀 있어서 빠진 항목도 덮어쓰지 않는다
        if (exists(id)) throw new IllegalArgumentException("이미 있는 이름입니다: " + id);
        if (id.isBlank() || id.contains(".")) throw new IllegalArgumentException("쓸 수 없는 이름입니다: " + id);
        change(id, path, yaml -> fill.accept(yaml.createSection(id)));
    }

    private void change(String id, Path path, Consumer<YamlConfiguration> change) {
        YamlConfiguration copy = copyOf(path);
        change.accept(copy);
        T value = null;
        try {
            value = parse(id, copy);
        } catch (IllegalArgumentException e) {
            if (!problems.containsKey(id)) throw e;
            problems.put(id, e.getMessage());
        }
        store(path, copy);
        files.homes.put(id, path);
        if (value == null) return;
        values.put(id, value);
        problems.remove(id);
    }

    public void remove(String id) {
        requireExists(id);
        Path path = files.homes.get(id);
        YamlConfiguration copy = copyOf(path);
        copy.set(id, null);
        store(path, copy);
        files.homes.remove(id);
        values.remove(id);
        problems.remove(id);
    }

    private void requireExists(String id) {
        if (!exists(id)) throw new IllegalArgumentException("없는 이름입니다: " + id);
    }

    /** 서버가 켜진 채로 파일을 직접 고쳤으면, 고친 것을 덮어쓰지 않게 거절한다. */
    private YamlConfiguration copyOf(Path path) {
        try {
            if (!saver.read(path).equals(files.texts.getOrDefault(path, ""))) {
                throw new IllegalArgumentException(path.getFileName() + " 파일을 직접 고친 내용이 있습니다. 다시 읽은 뒤에 고쳐 주세요.");
            }
        } catch (IOException e) {
            throw new IllegalArgumentException(path.getFileName() + " 파일을 읽을 수 없어 고치지 않았습니다.", e);
        }
        YamlConfiguration current = files.files.get(path);
        if (current == null) return newYaml();
        try {
            return parseText(path, current.saveToString());
        } catch (IOException e) {
            throw new IllegalStateException(e); // 방금 우리가 만든 글자라서 읽지 못할 수 없다
        }
    }

    private void store(Path path, YamlConfiguration yaml) {
        String text = yaml.saveToString();
        files.files.put(path, yaml);
        files.texts.put(path, text);
        saver.write(path, text);
    }
}
