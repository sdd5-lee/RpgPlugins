package org.rpg.rpgMob.content;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;
import java.util.logging.Logger;

/** 이름마다 항목이 하나씩 있는 YAML 파일들. 게임 안에서 고치면 검사한 뒤 바로 저장한다. */
public final class DefinitionStore<T> {

    @FunctionalInterface
    public interface Parser<T> {
        /** @throws IllegalArgumentException 잘못된 값이면 */
        T parse(String id, ConfigurationSection section);
    }

    private final FileSaver saver;
    private final Logger logger;
    private final Parser<T> parser;
    private Map<Path, YamlConfiguration> files = Map.of();
    private Map<String, Path> homes = Map.of();
    private Map<String, T> values = Map.of();

    public DefinitionStore(FileSaver saver, Logger logger, Parser<T> parser) {
        this.saver = saver;
        this.logger = logger;
        this.parser = parser;
    }

    /**
     * 모든 파일을 다시 읽는다. 잘못된 항목은 로그에 남기고 뺀다.
     *
     * @throws IOException 읽을 수 없는 파일이 하나라도 있으면. 이때는 전에 읽은 내용을 그대로 둔다
     */
    public void load(List<Path> paths) throws IOException {
        Map<Path, YamlConfiguration> nextFiles = new LinkedHashMap<>();
        Map<String, Path> nextHomes = new LinkedHashMap<>();
        Map<String, T> nextValues = new LinkedHashMap<>();
        for (Path path : paths) {
            YamlConfiguration yaml = parseText(path, saver.read(path));
            nextFiles.put(path, yaml);
            for (String id : yaml.getKeys(false)) {
                String where = path.getFileName() + "의 " + id;
                if (nextHomes.containsKey(id)) {
                    logger.warning(where + ": 같은 이름이 다른 파일에 있어 쓰지 않습니다.");
                    continue;
                }
                nextHomes.put(id, path);
                try {
                    nextValues.put(id, parse(id, yaml));
                } catch (IllegalArgumentException e) {
                    logger.warning(where + ": " + e.getMessage());
                }
            }
        }
        files = nextFiles;
        homes = nextHomes;
        values = nextValues;
    }

    private static YamlConfiguration parseText(Path path, String text) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException e) {
            throw new IOException("YAML 형식이 잘못되었습니다: " + path, e);
        }
        return yaml;
    }

    private T parse(String id, YamlConfiguration yaml) {
        ConfigurationSection section = yaml.getConfigurationSection(id);
        if (section == null) throw new IllegalArgumentException("항목의 형식이 잘못되었습니다");
        return parser.parse(id, section);
    }

    /** 없으면 null. */
    public T get(String id) {
        return values.get(id);
    }

    /** @throws IllegalArgumentException 없는 이름이면 */
    public T require(String id) {
        T value = values.get(id);
        if (value == null) throw new IllegalArgumentException("없는 이름입니다: " + id);
        return value;
    }

    public Collection<T> all() {
        return Collections.unmodifiableCollection(values.values());
    }

    public Set<String> ids() {
        return Collections.unmodifiableSet(values.keySet());
    }

    // ==========================================
    // 게임 안에서 고치기
    // ==========================================

    /** 바꾼 결과가 잘못되면 IllegalArgumentException을 던지고 아무것도 바꾸지 않는다. */
    public T edit(String id, Consumer<ConfigurationSection> change) {
        require(id);
        return change(id, homes.get(id), yaml -> {
            change.accept(yaml.getConfigurationSection(id));
            return yaml;
        });
    }

    public void setDrops(String id, List<Drop> drops) {
        edit(id, section -> section.set("drops", drops.stream().map(Drop::toMap).toList()));
    }

    /** @param path 새 항목을 적을 파일. 없으면 만든다 */
    public T add(String id, Path path, Consumer<ConfigurationSection> fill) {
        // 잘못 적혀 있어서 빠진 항목도 덮어쓰지 않는다
        if (homes.containsKey(id)) throw new IllegalArgumentException("이미 있는 이름입니다: " + id);
        return change(id, path, yaml -> {
            fill.accept(yaml.createSection(id));
            return yaml;
        });
    }

    private T change(String id, Path path, UnaryOperator<YamlConfiguration> change) {
        YamlConfiguration copy = change.apply(copyOf(path));
        T value = parse(id, copy);
        store(path, copy);
        homes.put(id, path);
        values.put(id, value);
        return value;
    }

    public void remove(String id) {
        require(id);
        Path path = homes.get(id);
        YamlConfiguration copy = copyOf(path);
        copy.set(id, null);
        store(path, copy);
        homes.remove(id);
        values.remove(id);
    }

    private YamlConfiguration copyOf(Path path) {
        YamlConfiguration current = files.get(path);
        if (current == null) return new YamlConfiguration();
        try {
            return parseText(path, current.saveToString());
        } catch (IOException e) {
            throw new IllegalStateException(e); // 방금 우리가 만든 글자라서 읽지 못할 수 없다
        }
    }

    private void store(Path path, YamlConfiguration yaml) {
        files.put(path, yaml);
        saver.write(path, yaml.saveToString());
    }
}
