package org.rpg.rpgCore.settings;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.rpg.rpgCore.file.FileSaver;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 게임 안에서 고칠 수 있는 설정 파일. 파일에 적힌 설명(#)은 그대로 남는다.
 * 고칠 때마다 파일을 다시 읽으므로, 서버가 켜진 채로 파일을 직접 고친 것도 덮어쓰지 않는다.
 */
public final class ConfigFile implements Node {

    private static final int LINE_WIDTH = 1000;

    @FunctionalInterface
    public interface Reader {
        /**
         * 값을 읽고 검사한다. 아직 적용하지는 않는다.
         *
         * @param problems 잘못된 값의 설명을 받는다. 게임 안에서 고칠 때 새 문제가 생기면 고친 것을 거절한다
         * @return 읽은 값을 적용하는 일
         */
        Runnable read(ConfigurationSection yaml, Consumer<String> problems);
    }

    private final Path file;
    private final FileSaver saver;
    private final Reader reader;
    private YamlConfiguration current = new YamlConfiguration();
    private List<String> problems = List.of();

    /** 읽기만 하고 적용하지는 않는다. 파일이 깨졌으면 비어 있는 것으로 보고, 고칠 때 거절한다. */
    public ConfigFile(Path file, FileSaver saver, Reader reader) {
        this.file = file;
        this.saver = saver;
        this.reader = reader;
        try {
            current = parse();
            List<String> found = new ArrayList<>();
            reader.read(current, found::add);
            problems = found;
        } catch (IllegalArgumentException e) {
            problems = List.of(e.getMessage());
        }
    }

    private YamlConfiguration parse() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().width(LINE_WIDTH);
        try {
            yaml.loadFromString(saver.read(file));
        } catch (IOException | InvalidConfigurationException e) {
            throw new IllegalArgumentException(file.getFileName() + "의 형식이 잘못되어 읽을 수 없습니다. 파일을 먼저 고쳐 주세요.", e);
        }
        return yaml;
    }

    /** 플러그인이 켜질 때 읽어 적용한다. 잘못된 값은 로그에 남긴다. 파일이 깨졌으면 비어 있는 것으로 보고 적용한다. */
    public void load(Logger logger) {
        List<String> found;
        try {
            found = reload();
        } catch (IllegalArgumentException e) {
            logger.log(Level.SEVERE, e.getMessage(), e.getCause());
            found = new ArrayList<>();
            current = new YamlConfiguration();
            Runnable apply = reader.read(current, found::add);
            problems = List.copyOf(found);
            apply.run();
        }
        for (String problem : found) logger.warning(file.getFileName() + ": " + problem);
    }

    /**
     * 파일을 다시 읽어 적용한다.
     *
     * @return 잘못 적힌 값의 설명. 그 값만 빼고 적용한다
     * @throws IllegalArgumentException 파일을 읽을 수 없으면. 이때는 아무것도 바뀌지 않는다
     */
    public List<String> reload() {
        YamlConfiguration next = parse();
        List<String> found = new ArrayList<>();
        Runnable apply = reader.read(next, found::add);
        current = next;
        problems = found;
        apply.run();
        return List.copyOf(found);
    }

    @Override
    public ConfigurationSection get() {
        return current;
    }

    @Override
    public void change(Consumer<ConfigurationSection> edit) {
        YamlConfiguration next = parse();
        edit.accept(next);
        List<String> found = new ArrayList<>();
        Runnable apply = reader.read(next, found::add);
        // 전부터 잘못 적혀 있던 다른 항목 때문에 고칠 수 없게 되지 않도록, 새로 생긴 문제만 본다
        for (String problem : found) if (!problems.contains(problem)) throw new IllegalArgumentException(problem);
        current = next;
        problems = found;
        saver.write(file, next.saveToString());
        apply.run();
    }
}
