package org.rpg.rpgDungeon.content;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.rpg.rpgItem.api.Grade;

import java.util.ArrayList;
import java.util.List;

/**
 * config.yml. 시간은 모두 틱이다.
 *
 * @param world           파티마다의 공간을 만드는 월드
 * @param maxOpen         동시에 열 수 있는 던전 수
 * @param idleTime        시작하지 않고 이만큼 지나면 닫는다
 * @param awaySeconds     접속이 끊긴 자리를 남기는 시간(초)
 * @param gateRange       입구를 정한 던전에 들어갈 때 모여야 하는 거리
 * @param closeGates      맵에 지은 방으로 걸어 들어가지 못하게 막는지
 * @param healthByPlayers 인원마다 보스와 무리의 체력에 곱하는 값. 1명부터 차례로
 */
public record Settings(String world, int maxOpen, int idleTime, int awaySeconds, int enterTime, double gateRange, boolean closeGates, Summoner summoner, Downed downed,
                       Gimmicks gimmicks, List<Double> healthByPlayers, Rewards rewards) {

    /** 말을 걸면 싸움이 시작되는 환영. */
    public record Summoner(int time, String name, EntityType entity, List<String> lines) {
    }

    /** @param health 일어난 뒤의 체력. 최대 체력의 % */
    public record Downed(int time, int reviveTime, double range, double health) {
    }

    /**
     * @param stunTime     성공했을 때 보스가 쓰러져 있는 시간
     * @param stunDamage   그동안 더 받는 피해(%)
     * @param retryTime    실패한 뒤 다시 나오기까지
     * @param maxFails     이만큼 실패하면 막힌 체력만 풀린다
     * @param endureTime   1명만 남았을 때 버티는 시간
     * @param singleMinus  한 명씩 맡는 자리 수 = 인원 - 이 값
     */
    public record Gimmicks(int stunTime, double stunDamage, int retryTime, int maxFails, int endureTime, int singleMinus) {
        /** 필요한 자리 수(9-4). */
        public int seats(int players, int each) {
            return Math.max(1, each <= 1 ? players - singleMinus : players / each);
        }
    }

    /**
     * @param share        상자를 받는 기준. 이 값 ÷ 인원 %를 넘어야 한다
     * @param lootTime     깬 뒤 상자를 깔 수 있는 시간
     * @param againTime    깬 뒤 환영이 다시 나타나기까지
     * @param announce     이 등급부터 빛기둥과 서버 전체 알림
     * @param rollsPerPlayer 싸움을 시작한 인원 1명마다 상자의 표를 뽑는 횟수. 적어도 한 번은 뽑는다
     * @param luckChance   행운 1마다 희귀한 것이 나올 확률이 늘어나는 %
     */
    public record Rewards(int dailyLimit, int resetHour, double share, int lootTime, int againTime, Grade announce, double rollsPerPlayer, double luckChance) {
        public int rolls(int players) {
            return Math.max(1, (int) Math.round(players * rollsPerPlayer));
        }
    }

    public double healthFor(int players) {
        return healthByPlayers.get(Math.clamp(players, 1, healthByPlayers.size()) - 1);
    }

    static Settings read(ConfigurationSection config) {
        List<Double> health = new ArrayList<>(config.contains("health-by-players") ? config.getDoubleList("health-by-players") : List.of(1.0, 1.0, 1.5, 2.0, 2.5, 3.0, 3.5, 4.0));
        if (health.isEmpty() || health.stream().anyMatch(value -> !(value > 0))) throw new IllegalArgumentException("health-by-players에는 0보다 큰 숫자를 1명부터 차례로 적습니다");
        EntityType entity;
        try {
            entity = EntityType.valueOf(config.getString("summoner.entity", EntityType.MANNEQUIN.name()).toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("없는 엔티티입니다 (summoner.entity): " + config.getString("summoner.entity"));
        }
        Class<?> type = entity.getEntityClass();
        if (type == null || !org.bukkit.entity.LivingEntity.class.isAssignableFrom(type) || entity == EntityType.PLAYER) {
            throw new IllegalArgumentException("summoner.entity에는 살아 있는 생물이나 MANNEQUIN을 적어 주세요");
        }
        Grade announce = Grade.find(config.getString("rewards.announce-grade", Grade.LEGENDARY.id()));
        if (announce == null) throw new IllegalArgumentException("없는 등급입니다 (rewards.announce-grade): " + config.getString("rewards.announce-grade"));
        String world = config.getString("world", "rpg_dungeons");
        if (!world.matches("[a-z0-9_]+")) throw new IllegalArgumentException("world에는 영어 소문자, 숫자, _만 쓸 수 있습니다: " + world);
        return new Settings(world, Yaml.whole(config, "max-open", 5, 1, 100), Yaml.ticks(config, "idle-seconds", 600, 86_400),
                Yaml.whole(config, "away-seconds", 300, 0, 3600), Yaml.ticks(config, "enter-seconds", 5, 60), Yaml.number(config, "gate-range", 30, 1, 1000), config.getBoolean("close-gates", true),
                new Summoner(Yaml.ticks(config, "summoner.seconds", 10, 120), Yaml.color(config.getString("summoner.name", "&b노른의 환영")), entity, Yaml.lines(config, "summoner.lines")),
                new Downed(Yaml.ticks(config, "downed.seconds", 30, 600), Math.max(1, Yaml.ticks(config, "downed.revive-seconds", 3, 60)),
                        Yaml.number(config, "downed.revive-range", 2.5, 0.5, 20), Yaml.number(config, "downed.health", 30, 1, 100)),
                new Gimmicks(Yaml.ticks(config, "gimmick.stun-seconds", 8, 120), Yaml.number(config, "gimmick.stun-damage", 25, 0, 1000),
                        Yaml.ticks(config, "gimmick.retry-seconds", 20, 600), Yaml.whole(config, "gimmick.max-fails", 3, 1, 100),
                        Math.max(1, Yaml.ticks(config, "gimmick.endure-seconds", 20, 600)), Yaml.whole(config, "gimmick.single-minus", 2, 0, 7)),
                List.copyOf(health),
                new Rewards(Yaml.whole(config, "rewards.daily-limit", 5, 0, 1000), Yaml.whole(config, "rewards.reset-hour", 5, 0, 23),
                        Yaml.number(config, "rewards.share", 30, 0, 100), Yaml.ticks(config, "rewards.loot-seconds", 120, 3600),
                        Yaml.ticks(config, "rewards.again-seconds", 15, 3600), announce,
                        Yaml.number(config, "rewards.rolls-per-player", 1, 0, 10), Yaml.number(config, "rewards.luck-chance", 0.5, 0, 100)));
    }
}
