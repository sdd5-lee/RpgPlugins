package org.farmPlugin.bankSystem;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 공격권 시스템 관련 런타임 설정 및 공용 로직.
 * AttackGuiManager(GUI 발급), AttackTicketListener(사용 처리), BankCommand(관리자 발급 명령어)에서
 * 공용으로 참조합니다.
 *
 * excludeOps 값과 개별 대상제외 목록은 attack_settings.yml 파일에 저장되어 서버 재시작 후에도 유지됩니다.
 * BankSystem의 onEnable()에서 반드시 AttackSettings.load(this)를 호출해야 합니다.
 * (쿨타임 기록은 여전히 메모리에만 저장되며, 재시작 시 초기화됩니다 - 의도된 동작)
 */
public class AttackSettings {

    private static boolean excludeOps = false;

    // 개별적으로 공격 대상에서 제외된 유저: UUID -> 등록 당시 닉네임 (운영자제외와는 별개의 목록)
    private static final Map<UUID, String> excludedTargets = new ConcurrentHashMap<>();

    private static File settingsFile;
    private static YamlConfiguration settingsConfig;

    // 배수 범위: -50% ~ +200% (최종 금액 = 기준금액 * (1 + 배수))
    public static final double MULTIPLIER_MIN = -0.8;
    public static final double MULTIPLIER_MAX = 2.5;

    // 공격권 발급 시 "지불(입력) 금액" 상한 - 배수 적용 후 최종 위력은 이보다 커질 수 있음
    public static final long MAX_ATTACK_AMOUNT = 5_000_000L;

    // 공격권 "발급(뽑기)" 쿨타임 - 지정 5분 / 랜덤 3분
    public static final long TARGETED_DRAW_COOLDOWN_MILLIS = 5 * 60 * 1000L;
    public static final long RANDOM_DRAW_COOLDOWN_MILLIS = 3 * 60 * 1000L;

    // 플레이어(발급 대상) UUID -> 마지막으로 해당 종류의 공격권을 발급받은 시각
    private static final Map<UUID, Long> lastTargetedDraw = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> lastRandomDraw = new ConcurrentHashMap<>();

    public static boolean isExcludeOps() {
        return excludeOps;
    }

    public static void setExcludeOps(boolean value) {
        excludeOps = value;
        save();
    }

    // ===== 개별 유저 공격 대상제외 =====

    public static boolean isExcludedTarget(UUID uuid) {
        return excludedTargets.containsKey(uuid);
    }

    /** 이미 등록되어 있었으면 false, 새로 등록됐으면 true */
    public static boolean addExcludedTarget(UUID uuid, String name) {
        boolean added = excludedTargets.put(uuid, name) == null;
        save();
        return added;
    }

    /** 등록되어 있어서 제거됐으면 true, 원래 없었으면 false */
    public static boolean removeExcludedTarget(UUID uuid) {
        boolean removed = excludedTargets.remove(uuid) != null;
        save();
        return removed;
    }

    public static Map<UUID, String> getExcludedTargets() {
        return excludedTargets;
    }

    // ===== 영속화 (attack_settings.yml) =====

    /** 플러그인 onEnable()에서 반드시 한 번 호출해야 합니다. 예: AttackSettings.load(this); */
    public static void load(JavaPlugin plugin) {
        settingsFile = new File(plugin.getDataFolder(), "attack_settings.yml");
        if (!settingsFile.exists()) {
            try {
                File parent = settingsFile.getParentFile();
                if (parent != null) parent.mkdirs();
                settingsFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().warning("attack_settings.yml 생성 실패: " + e.getMessage());
            }
        }

        settingsConfig = YamlConfiguration.loadConfiguration(settingsFile);

        excludeOps = settingsConfig.getBoolean("exclude-ops", false);

        excludedTargets.clear();
        if (settingsConfig.isConfigurationSection("excluded-targets")) {
            for (String key : settingsConfig.getConfigurationSection("excluded-targets").getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    String name = settingsConfig.getString("excluded-targets." + key, "알 수 없음");
                    excludedTargets.put(uuid, name);
                } catch (IllegalArgumentException ignored) {
                    // 잘못된 형식의 키는 무시
                }
            }
        }

        plugin.getLogger().info("[공격권 설정] 불러오기 완료 - 운영자제외: " + excludeOps
                + ", 개별 제외 대상: " + excludedTargets.size() + "명");
    }

    /** exclude-ops / 개별 제외 목록이 바뀔 때마다 자동으로 호출되어 파일에 즉시 반영합니다. */
    private static void save() {
        if (settingsConfig == null || settingsFile == null) {
            // load()가 아직 호출되지 않은 상태 (예: 서버 부팅 순서 문제) - 조용히 무시
            return;
        }

        settingsConfig.set("exclude-ops", excludeOps);

        settingsConfig.set("excluded-targets", null); // 기존 섹션 초기화 후 재작성
        for (Map.Entry<UUID, String> entry : excludedTargets.entrySet()) {
            settingsConfig.set("excluded-targets." + entry.getKey(), entry.getValue());
        }

        try {
            settingsConfig.save(settingsFile);
        } catch (IOException e) {
            System.err.println("[공격권 설정] attack_settings.yml 저장 실패: " + e.getMessage());
        }
    }

    private static final Random RANDOM = new Random();

    /** -50% ~ +200% 사이 무작위 배수를 굴립니다. */
    public static double rollMultiplier() {
        return MULTIPLIER_MIN + RANDOM.nextDouble() * (MULTIPLIER_MAX - MULTIPLIER_MIN);
    }

    /** 기준 금액에 배수를 적용한 최종 금액을 반환합니다. (최소 1원, 상한 없음 - 상한은 입력 금액 단계에서 적용) */
    public static long applyMultiplier(long baseAmount, double multiplier) {
        long result = Math.round(baseAmount + (baseAmount * multiplier));
        if (result < 1) result = 1;
        return result;
    }

    /** 발급 시 지불(입력) 금액을 300만원 상한으로 clamp합니다. */
    public static long capAmount(long amount) {
        return Math.min(amount, MAX_ATTACK_AMOUNT);
    }

    // ===== 발급(뽑기) 쿨타임 =====

    public static boolean isTargetedDrawOnCooldown(UUID uuid) {
        return isOnCooldown(lastTargetedDraw.get(uuid), TARGETED_DRAW_COOLDOWN_MILLIS);
    }

    public static long getTargetedDrawRemainingSeconds(UUID uuid) {
        return getRemainingSeconds(lastTargetedDraw.get(uuid), TARGETED_DRAW_COOLDOWN_MILLIS);
    }

    public static void markTargetedDrawn(UUID uuid) {
        lastTargetedDraw.put(uuid, System.currentTimeMillis());
    }

    public static boolean isRandomDrawOnCooldown(UUID uuid) {
        return isOnCooldown(lastRandomDraw.get(uuid), RANDOM_DRAW_COOLDOWN_MILLIS);
    }

    public static long getRandomDrawRemainingSeconds(UUID uuid) {
        return getRemainingSeconds(lastRandomDraw.get(uuid), RANDOM_DRAW_COOLDOWN_MILLIS);
    }

    public static void markRandomDrawn(UUID uuid) {
        lastRandomDraw.put(uuid, System.currentTimeMillis());
    }

    private static boolean isOnCooldown(Long last, long cooldownMillis) {
        if (last == null) return false;
        return System.currentTimeMillis() - last < cooldownMillis;
    }

    private static long getRemainingSeconds(Long last, long cooldownMillis) {
        if (last == null) return 0;
        long remain = cooldownMillis - (System.currentTimeMillis() - last);
        return Math.max(0, remain / 1000);
    }

    /** 초 단위 남은 시간을 "N분 M초" 형태로 포맷합니다. */
    public static String formatRemaining(long totalSeconds) {
        long m = totalSeconds / 60;
        long s = totalSeconds % 60;
        if (m > 0) return m + "분 " + s + "초";
        return s + "초";
    }
}