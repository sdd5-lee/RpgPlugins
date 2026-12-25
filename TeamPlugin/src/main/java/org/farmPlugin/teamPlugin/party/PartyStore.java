package org.farmPlugin.teamPlugin.party;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/** parties.yml을 읽고 쓴다. 쓰기는 스레드 하나에서 요청한 순서대로 하므로 오래된 저장이 새 저장을 덮지 않는다. */
public final class PartyStore {

    private static final int FORMAT_VERSION = 1;

    private final Path file;
    private final Logger logger;
    private final ExecutorService io = Executors.newSingleThreadExecutor(task -> new Thread(task, "TeamPlugin-저장"));

    public PartyStore(Path file, Logger logger) {
        this.file = file;
        this.logger = logger;
    }

    /** 읽지 못한 파일은 덮어쓰지 않도록 이름을 바꿔 남기고 빈 상태로 시작한다. */
    public List<SavedParty> load() throws IOException {
        if (Files.notExists(file)) return List.of();
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
            if (yaml.getInt("version") != FORMAT_VERSION) throw new IOException("모르는 형식 버전입니다: " + yaml.get("version"));
            return parse(yaml.getConfigurationSection("parties"));
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException e) {
            Path broken = file.resolveSibling(file.getFileName() + ".broken-" + System.currentTimeMillis());
            Files.move(file, broken);
            logger.log(Level.SEVERE, "파티 파일을 읽지 못해 빈 상태로 시작합니다. 원본: " + broken, e);
            return List.of();
        }
    }

    private static List<SavedParty> parse(ConfigurationSection section) {
        List<SavedParty> result = new ArrayList<>();
        if (section == null) return result;
        for (String id : section.getKeys(false)) {
            Map<UUID, String> members = new LinkedHashMap<>();
            for (Map<?, ?> raw : section.getMapList(id + ".members")) {
                members.put(UUID.fromString(String.valueOf(raw.get("uuid"))), String.valueOf(raw.get("name")));
            }
            result.add(new SavedParty(UUID.fromString(id), UUID.fromString(section.getString(id + ".leader", "")), members));
        }
        return result;
    }

    /** 메인 스레드에서 내용을 만들고, 쓰기는 저장 스레드에서 한다. */
    public void save(List<SavedParty> parties) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("version", FORMAT_VERSION);
        for (SavedParty party : parties) {
            String path = "parties." + party.id();
            yaml.set(path + ".leader", party.leader().toString());
            List<Map<String, String>> members = new ArrayList<>();
            party.members().forEach((uuid, name) -> {
                Map<String, String> raw = new LinkedHashMap<>();
                raw.put("uuid", uuid.toString());
                raw.put("name", name);
                members.add(raw);
            });
            yaml.set(path + ".members", members);
        }
        String text = yaml.saveToString();
        io.execute(() -> {
            try {
                write(text);
            } catch (IOException e) {
                logger.log(Level.SEVERE, "파티를 저장하지 못했습니다.", e);
            }
        });
    }

    /** 남은 저장을 모두 끝낸 뒤 닫는다. */
    public void close() {
        io.shutdown();
        try {
            if (!io.awaitTermination(30, TimeUnit.SECONDS)) logger.severe("30초 안에 파티 저장을 끝내지 못했습니다.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.severe("파티를 저장하는 중에 중단되었습니다.");
        }
    }

    private void write(String text) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
