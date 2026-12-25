package org.rpg.rpgCore.hook;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgCore.settings.ElementType;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.SectionType;
import org.rpg.rpgCore.settings.SettingsPage;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.DropStat;
import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.Stat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** RpgStat의 설정 창. RpgStat은 RpgCore 없이도 켜져야 해서 여기에 둔다. RpgStat이 있을 때만 불러온다. */
public final class StatSettings {

    private static final int MAX = 1_000_000;

    private StatSettings() {
    }

    public static void register(Plugin stat, RpgCoreApi core) {
        RpgStatApi api = stat.getServer().getServicesManager().load(RpgStatApi.class);
        ConfigFile file = core.openConfig(stat.getDataFolder().toPath().resolve("config.yml"), api::readConfig);
        core.registerSettings(SettingsPage.of(stat, core, "스탯, 피해, 버프", Material.NETHER_STAR, "rpgstat.admin", file, List.of(
                Fields.entries("buffs", "버프와 디버프", Material.POTION, buff(), "효과를 고치거나 새로 만듭니다."),
                Fields.page("level", "레벨과 포인트", Material.EXPERIENCE_BOTTLE, levelFields()),
                Fields.page("player-base", "기본 스탯", Material.PLAYER_HEAD, baseFields(), "장비가 없을 때의 스탯입니다."),
                Fields.page("general-stats", "포인트 효과", Material.NETHER_STAR, generalFields(), "1포인트에 오르는 세부 스탯입니다."),
                Fields.group("스탯 상한", Material.BARRIER, capFields(), "장비와 버프를 모두 합쳐도 넘지 못합니다."),
                Fields.page("damage", "피해 공식", Material.IRON_SWORD, damageFields()),
                Fields.page("vanilla", "바닐라 장비 환산", Material.IRON_CHESTPLATE, vanillaFields()),
                Fields.integer("items.adjust-amount", "스탯 조절권 한 장의 포인트", 10, 1, 1000, "조절권 한 장으로 되돌리는 최대 포인트입니다."),
                Fields.decimal("control-immunity", "다시 묶이지 않는 시간(초)", 3, 0.5, 0, 60, "속박이나 기절이 풀린 뒤의 시간입니다."),
                Fields.toggle("buff-action-bar", "화면 아래에 버프 보이기", true),
                Fields.texts("travel-commands", "보스전에서 막을 명령어", "이동이 금지된 동안 쓸 수 없습니다.", "/ 없이 적습니다.")),
                "레벨 포인트, 기본 스탯, 상한, 피해 공식, 버프"));
    }

    private static List<Field> levelFields() {
        return List.of(
                Fields.integer("max", "일반 최고 레벨", 99, 1, 1000, "§c유저가 생긴 뒤에는 바꾸지 마세요.", "초월한 유저의 레벨과 포인트가 달라집니다."),
                Fields.integer("points-per-level", "레벨마다 포인트", 5, 0, 1000, "줄이면 이미 더 많이 찍은 유저는 모두 되돌아갑니다."),
                Fields.integer("ascend-points", "초월 포인트", 20, 0, 10_000),
                Fields.integer("stat-cap", "스탯 하나의 최대 포인트", 200, 1, 100_000, "줄이면 넘은 만큼 되돌아갑니다."));
    }

    private static List<Field> baseFields() {
        List<Field> fields = new ArrayList<>();
        for (DetailStat stat : DetailStat.values()) {
            fields.add(Fields.decimal(stat.id() + ".start", stat.displayName() + " 시작값", 0, 1, 0, MAX, "1레벨일 때의 값입니다."));
            fields.add(Fields.decimal(stat.id() + ".per-level", stat.displayName() + " 레벨마다", 0, 0.1, 0, MAX, "레벨이 1 오를 때마다 더합니다."));
        }
        return fields;
    }

    private static List<Field> generalFields() {
        List<Field> fields = new ArrayList<>();
        for (GeneralStat stat : GeneralStat.values()) {
            List<Field> details = new ArrayList<>();
            for (DetailStat detail : DetailStat.values()) {
                details.add(Fields.optional(detail.id(), detail.displayName(), 0.05, 0, 1000, "오르지 않음", stat.displayName() + " 1포인트에 오르는 값입니다."));
            }
            fields.add(Fields.page(stat.id(), stat.displayName(), Material.NETHER_STAR, details));
        }
        return fields;
    }

    private static List<Field> capFields() {
        List<Field> fields = new ArrayList<>();
        for (DetailStat stat : DetailStat.values()) {
            String[] help = stat == DetailStat.MAX_HEALTH
                    ? new String[]{"유저에게만 적용합니다.", "1024를 넘기려면 spigot.yml의", "maxHealth.max도 올려야 합니다."} : new String[0];
            fields.add(Fields.optional("caps." + stat.id(), stat.displayName(), stat.percentUnit() ? 1 : 10, 0, MAX, "제한 없음", help));
        }
        fields.add(Fields.decimal("luck-cap", DropStat.LUCK.displayName(), 100, 1, 0, MAX, "드롭에만 쓰는 스탯입니다."));
        return fields;
    }

    private static List<Field> damageFields() {
        return List.of(
                Fields.decimal("formula-base", "방어 공식의 기본값", 20, 1, 1, MAX, "피해 = 공격력 x K / (K + 방어력)", "K = 기본값 + 레벨마다 x 공격자 레벨", "크게 하면 방어력이 약해집니다."),
                Fields.decimal("formula-per-level", "방어 공식의 레벨마다", 5, 0.5, 0, MAX),
                Fields.decimal("minimum", "최소 피해", 1, 1, 0, MAX),
                Fields.decimal("sweep", "휩쓸기 배율", 0.3, 0.05, 0, 10),
                Fields.decimal("buff-limit", "버프 합계의 한도(%)", 50, 5, 0, 1000, "주는 피해와 받는 피해 버프를", "모두 더한 값의 한도입니다."),
                Fields.toggle("pvp-enabled", "유저끼리 싸우기", false),
                Fields.decimal("pvp", "유저끼리의 피해 배율", 0.5, 0.05, 0, 10),
                Fields.decimal("vanilla-mob-attack", "바닐라 몬스터 공격력 배율", 5, 0.5, 0, 1000, "스탯이 없는 몬스터의 피해에 곱합니다."));
    }

    private static List<Field> vanillaFields() {
        return List.of(
                Fields.decimal("weapon-attack", "무기 공격력 배율", 1, 0.1, 0, 1000),
                Fields.decimal("armor-defense", "갑옷 방어력 배율", 0.5, 0.1, 0, 1000),
                Fields.decimal("bow-attack", "활 공격력", 6, 1, 0, MAX),
                Fields.decimal("crossbow-attack", "쇠뇌 공격력", 7, 1, 0, MAX),
                Fields.decimal("sharpness-percent", "날카로움 레벨마다(%)", 2, 0.5, 0, 1000),
                Fields.decimal("power-percent", "힘 인챈트 레벨마다(%)", 2, 0.5, 0, 1000),
                Fields.decimal("protection-percent", "보호 레벨마다(%)", 1, 0.5, 0, 1000),
                Fields.decimal("strength-potion-percent", "힘 물약 단계마다(%)", 10, 1, 0, 1000),
                Fields.decimal("weakness-potion-percent", "나약함 물약 단계마다(%)", 10, 1, 0, 100),
                Fields.materials("magic-weapons", "마법 피해를 주는 무기", "RPG 장비는 장비마다 따로 정합니다."));
    }

    // ==========================================
    // 버프
    // ==========================================

    private static SectionType buff() {
        List<Field> periodic = List.of(
                Fields.decimal("interval", "간격(초)", 1, 0.5, 0.05, 600),
                Fields.optionalTiers("damage", "피해(%)", 1, 0, 10_000, "건 대상의 공격력과 마법 공격력 중", "높은 값의 %입니다."),
                Fields.choice("kind", "피해 종류", "physical", () -> Fields.options("physical", "물리", "magic", "마법")),
                Fields.decimal("moving", "움직일 때 피해 배율", 1, 0.1, 0, 100),
                Fields.optionalTiers("heal", "회복(%)", 0.5, 0, 100, "최대 체력의 %입니다."));
        List<Field> boss = List.of(
                Fields.toggle("persistent", "풀어 줄 때까지 유지", false, "죽거나 다시 접속해도 남습니다.", "지속 시간은 쓰지 않습니다."),
                Fields.text("description", "걸릴 때 보여 줄 설명", ""),
                Fields.optionalTiers("consumable-healing", "물약과 음식의 회복량(%)", 5, -100, 1000, "-50이면 절반만 회복합니다."),
                Fields.optionalTiers("potion-limit", "쓸 수 있는 물약 수", 1, 0, 1000, "모두 0이면 제한이 없습니다."),
                Fields.toggle("darkness", "먼 곳이 어두워짐", false),
                Fields.optionalTiers("outside-damage", "구역 밖 피해(%)", 0.5, 0, 100, "정한 구역 밖에서 1초마다", "최대 체력의 %만큼 받습니다."),
                Fields.texts("blocked-skills", "막을 스킬", "스킬의 id를 적습니다."));
        List<Field> fields = List.of(
                Fields.text("name", "이름", null),
                Fields.toggle("harmful", "해로운 효과", false, "상태 저항으로 짧아집니다."),
                Fields.tiers("duration", "지속 시간(초)", 10, 1, 0.05, 86_400),
                Fields.list("stats", "스탯 변화", Material.NETHER_STAR, statChange()),
                Fields.page("periodic", "주기 효과", Material.CLOCK, periodic, "일정한 간격으로 피해나 회복을 줍니다."),
                Fields.optionalTiers("damage-dealt", "주는 피해(%)", 1, -100, 1000),
                Fields.optionalTiers("damage-taken", "받는 피해(%)", 1, -100, 1000, "-10이면 10% 덜 받습니다."),
                Fields.optionalTiers("healing-received", "받는 회복(%)", 5, -100, 1000),
                Fields.optionalTiers("reflect", "피해 반사(%)", 1, 0, 1000),
                Fields.optionalTiers("shield", "보호막(%)", 1, 0, 1000, "최대 체력의 %만큼 피해를 대신 받습니다."),
                Fields.choices("restrict", "막는 행동", () -> Fields.options("move", "이동", "attack", "공격", "skill", "스킬", "travel", "귀환과 이동 아이템")),
                Fields.toggle("players-only", "유저에게만 걸림", false),
                Fields.texts("tags", "면역 분류", "몬스터의 면역에 이 이름을 적으면 걸리지 않습니다.", "control은 풀린 뒤 잠시 다시 걸리지 않습니다."),
                Fields.group("보스전 규칙", Material.WITHER_SKELETON_SKULL, boss));
        return new SectionType("효과", (id, now) -> Menu.button(now.getBoolean("harmful") ? Material.SPLASH_POTION : Material.POTION,
                (now.getBoolean("harmful") ? "§c" : "§a") + now.getString("name", id), Fields.summary(fields, now)), fields, draft -> {
            draft.set("name", "새 효과");
            draft.set("duration", List.of(10, 10, 10));
        }, "§7스킬, 장비, 몬스터가 이 효과를 쓰고 있으면", "§7그 부분이 작동하지 않습니다.");
    }

    private static ElementType statChange() {
        return new ElementType("스탯", Material.NETHER_STAR, StatSettings::describe, now -> List.of(
                Fields.choice("stat", "스탯", GeneralStat.STRENGTH.id(), StatSettings::statNames),
                Fields.choice("type", "계산", "flat", () -> Fields.options("flat", "더하기", "percent", "%로 늘리기")),
                Fields.tiers("amount", "변화", 10, 1, -MAX, MAX, "음수면 줄어듭니다.")), draft -> {
        });
    }

    private static String describe(ConfigurationSection now) {
        Object amount = now.get("amount");
        return statNames().getOrDefault(now.getString("stat", ""), "없는 스탯") + " " + amount + ("percent".equals(now.getString("type")) ? "%" : "");
    }

    private static Map<String, String> statNames() {
        Map<String, String> result = new LinkedHashMap<>();
        List<Stat> stats = new ArrayList<>(List.of(GeneralStat.values()));
        stats.addAll(List.of(DetailStat.values()));
        stats.addAll(List.of(DropStat.values()));
        for (Stat stat : stats) result.put(stat.id(), stat.displayName());
        return result;
    }
}
