package org.rpg.rpgCore.core;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 유저 한 명의 파일 내용. */
final class PlayerData {

    static final int FORMAT_VERSION = 1;

    /** 모듈별 값은 여기에 바로 읽고 쓴다. 모르는 항목도 그대로 남는다. */
    private final YamlConfiguration yaml;
    /** 받은 출처와 시각. */
    final Map<String, Long> claims = new LinkedHashMap<>();
    final List<Mail> mailbox = new ArrayList<>();
    /** 저장 스레드가 실패를 알릴 때도 바꾼다. */
    volatile boolean dirty;

    PlayerData() {
        yaml = new YamlConfiguration();
    }

    PlayerData(String text) throws IOException, InvalidConfigurationException {
        this();
        yaml.loadFromString(text);
        if (!yaml.isInt("version")) throw new IOException("필수 항목이 없습니다: version");
        if (yaml.getInt("version") > FORMAT_VERSION) throw new IOException("더 새로운 버전의 파일입니다");
        for (Map<?, ?> raw : yaml.getMapList("claims")) {
            if (!(raw.get("source") instanceof String source) || !(raw.get("time") instanceof Number time)) {
                throw new IOException("받은 보상 기록이 깨졌습니다");
            }
            claims.put(source, time.longValue());
        }
        for (Map<?, ?> raw : yaml.getMapList("mailbox")) {
            if (!(raw.get("item") instanceof String item) || !(raw.get("time") instanceof Number time)) {
                throw new IOException("보관함 기록이 깨졌습니다");
            }
            mailbox.add(new Mail(item, String.valueOf(raw.get("origin")), time.longValue()));
        }
    }

    ConfigurationSection module(String name) {
        if (name.isBlank() || name.indexOf('.') >= 0) throw new IllegalArgumentException("모듈 이름이 잘못되었습니다: " + name);
        String path = "modules." + name;
        ConfigurationSection section = yaml.getConfigurationSection(path);
        return section != null ? section : yaml.createSection(path);
    }

    String serialize() {
        yaml.set("version", FORMAT_VERSION);
        List<Map<String, Object>> claimList = new ArrayList<>();
        // 출처에 점이 들어갈 수 있어 키로 쓰지 않는다
        claims.forEach((source, time) -> claimList.add(ordered("source", source, "time", time)));
        yaml.set("claims", claimList);
        List<Map<String, Object>> mails = new ArrayList<>();
        for (Mail mail : mailbox) {
            Map<String, Object> raw = ordered("origin", mail.origin(), "time", mail.time());
            raw.put("item", mail.encoded());
            mails.add(raw);
        }
        yaml.set("mailbox", mails);
        return yaml.saveToString();
    }

    private static Map<String, Object> ordered(String key1, Object value1, String key2, Object value2) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put(key1, value1);
        result.put(key2, value2);
        return result;
    }
}
