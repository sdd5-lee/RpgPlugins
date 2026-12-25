package org.rpg.rpgStat.player;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.core.LevelRules;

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
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 유저마다 파일 하나에 저장한다. 읽기와 쓰기를 스레드 하나에서 요청한 순서대로 처리하므로
 * 오래된 저장이 새 저장을 덮거나, 재접속할 때 저장 전의 값을 읽는 일이 없다.
 */
public final class PlayerDataStore {

    private static final int FORMAT_VERSION = 2;

    private final Path folder;
    /** 메인 스레드에서 바꾸고 저장 스레드에서 읽는다. */
    private volatile LevelRules rules;
    private final Logger logger;
    private final ExecutorService io = Executors.newSingleThreadExecutor(task -> new Thread(task, "RpgStat-저장"));

    public PlayerDataStore(Path folder, LevelRules rules, Logger logger) throws IOException {
        this.folder = Files.createDirectories(folder);
        this.rules = rules;
        this.logger = logger;
    }

    public void setRules(LevelRules rules) {
        this.rules = rules;
    }

    /** 파일이 없으면 새 유저다. 읽지 못하면 초기값으로 덮어쓰지 않도록 예외를 던진다. */
    public PlayerData load(UUID uuid) throws IOException {
        try {
            return io.submit(() -> read(uuid)).get();
        } catch (ExecutionException e) {
            throw new IOException("유저 파일을 읽지 못했습니다: " + uuid, e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("유저 파일을 읽는 중에 중단되었습니다: " + uuid, e);
        }
    }

    /** 메인 스레드에서 내용을 만들고, 쓰기는 저장 스레드에서 한다. */
    public void save(UUID uuid, PlayerData data) {
        String text = serialize(data);
        io.execute(() -> {
            try {
                write(uuid, text);
            } catch (IOException e) {
                logger.log(Level.SEVERE, "유저 스탯을 저장하지 못했습니다: " + uuid, e);
            }
        });
    }

    /** 남은 저장을 모두 끝낸 뒤 닫는다. */
    public void close() {
        io.shutdown();
        try {
            if (!io.awaitTermination(30, TimeUnit.SECONDS)) logger.severe("30초 안에 유저 스탯 저장을 끝내지 못했습니다.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            logger.severe("유저 스탯을 저장하는 중에 중단되었습니다.");
        }
    }

    private Path file(UUID uuid) {
        return folder.resolve(uuid + ".yml");
    }

    private PlayerData read(UUID uuid) throws IOException, InvalidConfigurationException {
        LevelRules rules = this.rules; // 읽는 동안 설정이 바뀌어도 같은 규칙으로 본다
        PlayerData data = new PlayerData();
        Path file = file(uuid);
        if (Files.notExists(file)) return data;

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        if (!yaml.isInt("version") || !yaml.isInt("level")) throw new IOException("필수 항목이 없습니다: " + file);
        if (yaml.getInt("version") > FORMAT_VERSION) throw new IOException("더 새로운 버전의 파일입니다: " + file);

        data.setLevel(rules.clamp(yaml.getInt("level")));
        data.setBonusPoints(yaml.getInt("bonus-points"));
        for (Map<?, ?> raw : yaml.getMapList("grants")) {
            if (raw.get("source") instanceof String source && raw.get("amount") instanceof Number amount) {
                data.addGrant(source, amount.intValue());
            }
        }
        // 버전 1의 행운 포인트는 읽지 않는다. 남은 포인트는 받은 양에서 찍은 양을 빼서 구하므로 저절로 되돌아온다.
        for (GeneralStat stat : GeneralStat.values()) {
            int amount = yaml.getInt("points." + stat.id());
            if (amount > rules.statCap()) {
                logger.info(uuid + ": " + stat.displayName() + "의 상한을 넘은 " + (amount - rules.statCap()) + "포인트를 되돌렸습니다.");
                amount = rules.statCap();
            }
            if (amount > 0) data.setPoints(stat, amount);
        }
        if (data.availablePoints(rules) < 0) {
            logger.warning(uuid + ": 받은 포인트보다 많이 찍혀 있어 모두 되돌렸습니다. (설정이 바뀌었을 수 있습니다)");
            data.clearPoints();
        }
        data.setHealthRatio(Math.clamp(yaml.getDouble("health-ratio", 1), 0, 1));

        List<PlayerData.SavedBuff> buffs = new ArrayList<>();
        for (Map<?, ?> raw : yaml.getMapList("buffs")) {
            if (raw.get("id") instanceof String id && raw.get("tier") instanceof Number tier
                    && raw.get("ticks") instanceof Number ticks) {
                buffs.add(new PlayerData.SavedBuff(id, tier.intValue(), ticks.intValue(), parseUuid(raw.get("source")),
                        number(raw.get("source-attack")), number(raw.get("shield")), (int) number(raw.get("potions-used"))));
            }
        }
        data.setBuffs(buffs);
        data.takeDirty();
        return data;
    }

    private static UUID parseUuid(Object value) {
        if (!(value instanceof String text)) return null;
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static double number(Object value) {
        return value instanceof Number number ? number.doubleValue() : 0;
    }

    private static String serialize(PlayerData data) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("version", FORMAT_VERSION);
        yaml.set("level", data.level());
        yaml.set("bonus-points", data.bonusPoints());
        for (GeneralStat stat : GeneralStat.values()) yaml.set("points." + stat.id(), data.points(stat));
        List<Map<String, Object>> grants = new ArrayList<>();
        data.grants().forEach((source, amount) -> grants.add(Map.of("source", source, "amount", amount)));
        yaml.set("grants", grants);
        yaml.set("health-ratio", data.healthRatio());
        List<Map<String, Object>> buffs = new ArrayList<>();
        for (PlayerData.SavedBuff buff : data.buffs()) {
            Map<String, Object> raw = new LinkedHashMap<>();
            raw.put("id", buff.id());
            raw.put("tier", buff.tier());
            raw.put("ticks", buff.ticks());
            if (buff.source() != null) raw.put("source", buff.source().toString());
            raw.put("source-attack", buff.sourceAttack());
            raw.put("shield", buff.shield());
            if (buff.potionsUsed() > 0) raw.put("potions-used", buff.potionsUsed());
            buffs.add(raw);
        }
        yaml.set("buffs", buffs);
        return yaml.saveToString();
    }

    private void write(UUID uuid, String text) throws IOException {
        Path target = file(uuid);
        Path temp = folder.resolve(uuid + ".yml.tmp");
        Files.writeString(temp, text, StandardCharsets.UTF_8);
        try {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
