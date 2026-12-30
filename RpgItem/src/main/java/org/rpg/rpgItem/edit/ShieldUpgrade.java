package org.rpg.rpgItem.edit;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.rpg.rpgItem.content.EquipSlot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Stream;

/**
 * 방패가 왼손의 보조 장비이던 때의 설정 파일을 고쳐, 방패를 주로 쓰는 손의 무기로 만든다.
 * 바꾼 표시로 config.yml의 방패에 공격 속도를 적는다. 그 뒤에는 관리자가 부위를 되돌려도 건드리지 않는다.
 */
public final class ShieldUpgrade {

    private static final String SHIELD = "shield";
    private static final String SPEED = "weapon-types.shield.attack-speed";
    private static final double DEFAULT_SPEED = 1.2;
    /** 처음부터 들어 있는 방패의 공격력. 새로 만드는 파일의 값과 같다. */
    private static final Map<String, Integer> ATTACK = Map.of("traveler_shield", 5, "hrungnir_shield", 70, "svalinn", 88);

    private final Path folder;
    private final Logger logger;

    public ShieldUpgrade(Path folder, Logger logger) {
        this.folder = folder;
        this.logger = logger;
    }

    /** 다른 곳에서 파일을 읽기 전에 부른다. 읽지 못하는 파일이 있으면 아무것도 바꾸지 않는다. */
    public void run() {
        try {
            Path configFile = folder.resolve(ItemFiles.CONFIG);
            if (Files.notExists(configFile)) return;
            YamlConfiguration config = load(configFile);
            if (!config.isConfigurationSection("weapon-types.shield") || config.contains(SPEED)) return;

            Map<Path, YamlConfiguration> changed = new LinkedHashMap<>();
            List<String> names = new ArrayList<>();
            for (Path file : equipmentFiles()) {
                YamlConfiguration yaml = load(file);
                List<String> found = change(yaml);
                if (found.isEmpty()) continue;
                changed.put(file, yaml);
                names.addAll(found);
            }
            for (Map.Entry<Path, YamlConfiguration> entry : changed.entrySet()) save(entry.getKey(), entry.getValue());
            // 중간에 멈추면 다음에 이어서 하도록 표시는 마지막에 한다
            config.set(SPEED, DEFAULT_SPEED);
            save(configFile, config);
            logger.info("방패를 오른손에 드는 무기로 바꾸고 공격력을 넣었습니다: " + String.join(", ", names));
        } catch (IOException | InvalidConfigurationException e) {
            logger.log(Level.WARNING, "방패를 무기로 바꾸지 못했습니다. 설정 파일을 고친 뒤 서버를 다시 켜 주세요.", e);
        }
    }

    private List<Path> equipmentFiles() throws IOException {
        List<Path> files = new ArrayList<>();
        Path equipment = folder.resolve("equipment");
        if (Files.isDirectory(equipment)) {
            try (Stream<Path> found = Files.walk(equipment)) {
                files.addAll(found.filter(path -> Files.isRegularFile(path) && path.toString().endsWith(".yml")).sorted().toList());
            }
        }
        Path edited = folder.resolve("custom-equipment.yml");
        if (Files.exists(edited)) files.add(edited);
        return files;
    }

    /** @return 바꾼 방패의 이름 */
    private static List<String> change(YamlConfiguration yaml) {
        List<String> names = new ArrayList<>();
        for (String id : yaml.getKeys(false)) {
            ConfigurationSection item = yaml.getConfigurationSection(id);
            if (item == null || !SHIELD.equals(item.getString("weapon-type")) || EquipSlot.find(item.getString("slot", "")) != EquipSlot.OFFHAND) continue;
            item.set("slot", EquipSlot.MAINHAND.id());
            // 관리자가 만든 방패는 전설 방패와 비슷하게 레벨에 맞춘다
            if (!item.contains("stats.attack")) item.set("stats.attack", ATTACK.getOrDefault(id, (int) Math.round(5 + item.getInt("level", 1) * 0.75)));
            names.add(id);
        }
        return names;
    }

    private static YamlConfiguration load(Path file) throws IOException, InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.options().width(1000);
        yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        return yaml;
    }

    private static void save(Path file, YamlConfiguration yaml) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, yaml.saveToString(), StandardCharsets.UTF_8);
        Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
    }
}
