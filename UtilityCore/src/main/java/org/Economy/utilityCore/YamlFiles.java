package org.Economy.utilityCore;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.logging.Level;

/** 플러그인이 게임 안에서 바꾸는 파일을 읽고 쓴다. */
public final class YamlFiles {

    private YamlFiles() {
    }

    /** 파일이 없으면 비어 있다. 읽을 수 없는 파일은 다음 저장 때 덮어쓰지 않도록 따로 남긴다. */
    public static YamlConfiguration read(Plugin plugin, File file) {
        YamlConfiguration yaml = new YamlConfiguration();
        if (!file.exists()) return yaml;
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException e) {
            File broken = new File(file.getParentFile(), file.getName().replace(".yml", "") + "-broken-" + System.currentTimeMillis() + ".yml");
            plugin.getLogger().log(Level.SEVERE, file.getName() + "을(를) 읽지 못했습니다. 원래 파일은 " + broken.getName() + "에 남깁니다.", e);
            try {
                Files.copy(file.toPath(), broken.toPath());
            } catch (IOException copyFailed) {
                plugin.getLogger().log(Level.SEVERE, broken.getName() + "을(를) 만들지 못했습니다.", copyFailed);
            }
        }
        return yaml;
    }

    /** 쓰는 도중에 서버가 꺼져도 예전 내용이 남도록, 다른 파일에 다 쓴 뒤에 바꾼다. */
    public static void write(Plugin plugin, FileConfiguration yaml, File file) {
        Path target = file.toPath();
        Path temp = target.resolveSibling(file.getName() + ".tmp");
        try {
            Files.createDirectories(target.getParent());
            Files.writeString(temp, yaml.saveToString(), StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, file.getName() + "을(를) 저장하지 못했습니다.", e);
        }
    }
}
