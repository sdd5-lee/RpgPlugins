package org.rpg.rpgSkill.edit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.ElementType;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.SectionType;
import org.rpg.rpgCore.settings.Sections;
import org.rpg.rpgCore.settings.SettingsMenu;
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgSkill.skill.PassiveEffect;
import org.rpg.rpgSkill.skill.SkillCategory;
import org.rpg.rpgSkill.skill.SkillDefinition;
import org.rpg.rpgSkill.skill.SkillRegistry;
import org.rpg.rpgSkill.skill.SkillType;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.DropStat;
import org.rpg.rpgStat.api.GeneralStat;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.Stat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/** 스킬 하나를 고치는 칸들. */
final class SkillFields {

    private static final Pattern VALUE_NAME = Pattern.compile("[\\p{L}\\p{N}_-]+");
    private static final Map<String, String> VALUE_NAMES = Map.of("damage", "피해(%)", "heal", "회복", "value", "효과의 크기", "count", "개수",
            "tier", "버프의 단계(1~3)");

    private static final String REFERENCE = "숫자를 적거나, 레벨마다 바뀌면 수치의 이름을 적습니다.";

    private final SkillService service;
    private final RpgStatApi stats;

    SkillFields(SkillService service, RpgStatApi stats) {
        this.service = service;
        this.stats = stats;
    }

    SectionType type(int defaultMaxLevel) {
        return new SectionType("스킬", (id, now) -> {
            Material icon = Material.matchMaterial(now.getString("icon", "BOOK"));
            List<String> lore = new ArrayList<>(now.getStringList("description").stream().map(line -> "§7" + line).toList());
            lore.addAll(Fields.summary(fields(now, defaultMaxLevel), now).stream().limit(6).toList());
            return Menu.button(icon == null || !icon.isItem() ? Material.BARRIER : icon, "§b" + now.getString("name", id), lore);
        }, now -> fields(now, defaultMaxLevel), draft -> {
            draft.set("name", "새 스킬");
            draft.set("category", SkillCategory.COMMON.id());
            draft.set("type", SkillType.ATTACK.id());
            draft.set("icon", Material.BOOK.name());
            draft.set("cooldown", 10);
            draft.set("mythic", service.registry().all().stream().filter(skill -> skill.type() == SkillType.ATTACK).map(SkillDefinition::mythic).findFirst().orElse("RPG_slam"));
            draft.set("values.damage", 100);
        }, List.of("§7배운 유저는 쓸 수 없게 됩니다.", "§7같은 이름으로 다시 만들면 돌아옵니다."));
    }

    private List<Field> fields(ConfigurationSection now, int defaultMaxLevel) {
        boolean passive = SkillType.PASSIVE.id().equals(now.getString("type"));
        boolean classSkill = SkillCategory.CLASS.id().equals(now.getString("category"));
        List<Field> fields = new ArrayList<>();
        fields.add(Fields.text("name", "이름", null));
        fields.add(Fields.lines("description", "설명", "{damage}처럼 수치의 이름을 적으면 값으로 바뀝니다."));
        fields.add(Fields.material("icon", "그림", Material.BOOK));
        fields.add(Fields.choice("category", "분류", null, SkillFields::categories));
        fields.add(Fields.kind("type", "종류", null, SkillFields::types)); // 아래 칸이 바뀌어도 이 버튼은 움직이지 않게 앞에 둔다
        if (!passive) fields.add(new LevelValueField("cooldown", "재사용 대기(초)", false, 1));
        fields.add(Fields.button(Material.ANVIL, "수치", SkillFields::describeValues, SkillFields::openValues, "피해와 회복, 버프의 단계입니다."));
        fields.add(Fields.integer("max-level", "최고 레벨", defaultMaxLevel, 1, 1000));
        if (passive) {
            fields.add(Fields.list("effects", "패시브 효과", Material.ENCHANTED_BOOK, passiveEffect()));
        } else {
            fields.add(Fields.choice("kind", "피해 종류", "higher", () -> Fields.options("physical", "물리", "magic", "마법", "higher", "높은 쪽")));
            fields.add(Fields.page("target", "필요한 대상", Material.TARGET, List.of(
                    Fields.choice("type", "대상", "none", () -> Fields.options("none", "필요 없음", "enemy", "적", "ally", "동료")),
                    Fields.decimal("range", "고를 수 있는 거리(칸)", SkillRegistry.DEFAULT_RANGE, 0.5, 0.5, 100),
                    Fields.toggle("self", "동료가 없으면 자신에게", true)), "바라보는 대상이 있어야 쓸 수 있게 합니다."));
            fields.add(Fields.toggle("ignore-silence", "침묵 중에도 사용", false));
        }
        fields.add(Fields.suggest("mythic", "나가는 효과", passive ? "" : null, this::mythicNames, "MythicMobs 스킬의 이름입니다.", "다른 스킬의 효과를 골라 쓸 수 있습니다.", "범위와 이펙트는 MythicMobs 파일에 있습니다."));
        fields.add(Fields.toggle("heal", "회복 스킬", false, "치유 스킬에만 붙는 장비 효과가 확인합니다."));
        fields.add(Fields.conditions("conditions", "배울 수 있는 조건", "직업과 전직 단계를 여기에 적습니다."));
        fields.add(Fields.conditions("cast-conditions", "쓸 때의 조건"));
        fields.add(Fields.choice("acquire", "배우는 방법", classSkill ? "auto" : "grant", () -> Fields.options("auto", "조건을 채우면 저절로", "grant", "스킬북이나 보상")));
        fields.add(Fields.text("source", "배우는 곳의 안내", "", "잠겨 있을 때 보여 줍니다."));
        return fields;
    }

    // ==========================================
    // 수치
    // ==========================================

    private static List<String> describeValues(ConfigurationSection skill) {
        ConfigurationSection values = Sections.copy(skill.getConfigurationSection("values"));
        return Fields.summary(valueFields(values), values);
    }

    private static void openValues(SettingsMenu skill, Player player) {
        SettingsMenu values = new SettingsMenu(skill.editing(), "§8수치", skill.node().child("values"), SkillFields::valueFields, skill.returnTo(player));
        values.withAction(Menu.button(Material.LIME_CONCRETE, "§a수치 더하기", List.of("§7설명과 효과에서 이름으로 씁니다.")), viewer -> addValue(values, viewer))
                .open(player);
    }

    private static List<Field> valueFields(ConfigurationSection values) {
        return values.getKeys(false).stream().<Field>map(name -> new LevelValueField(name, VALUE_NAMES.getOrDefault(name, name), true, 1, "이름: " + name)).toList();
    }

    private static void addValue(SettingsMenu menu, Player player) {
        ChatPrompt.ask(menu.plugin(), player, "수치의 이름을 입력하세요. 피해는 damage, 버프의 단계는 tier입니다.", name -> menu.attempt(player, () -> {
            if (!VALUE_NAME.matcher(name).matches()) throw new IllegalArgumentException("이름에는 글자, 숫자, -, _만 쓸 수 있습니다.");
            menu.node().change(section -> {
                if (section.contains(name)) throw new IllegalArgumentException("이미 있는 수치입니다: " + name);
                section.set(name, 1);
            });
        }), menu.returnTo(player));
    }

    // ==========================================
    // 패시브
    // ==========================================

    private ElementType passiveEffect() {
        return new ElementType("효과", Material.ENCHANTED_BOOK, now -> {
            PassiveEffect.Kind kind = PassiveEffect.Kind.find(now.getString("type", ""));
            return kind == null ? "없는 종류" : kind.displayName();
        }, this::passiveFields, draft -> {
            draft.set("type", PassiveEffect.Kind.STAT.id());
            draft.set("stat", DetailStat.ATTACK.id());
        });
    }

    private List<Field> passiveFields(ConfigurationSection now) {
        PassiveEffect.Kind kind = PassiveEffect.Kind.find(now.getString("type", ""));
        List<Field> fields = new ArrayList<>();
        fields.add(Fields.kind("type", "하는 일", null, () -> {
            Map<String, String> kinds = new LinkedHashMap<>();
            for (PassiveEffect.Kind each : PassiveEffect.Kind.values()) kinds.put(each.id(), each.displayName());
            return kinds;
        }));
        if (kind == null) return fields;
        if (kind == PassiveEffect.Kind.STAT) {
            fields.add(Fields.choice("stat", "스탯", null, SkillFields::statNames));
            fields.add(Fields.choice("add", "계산", "flat", () -> Fields.options("flat", "더하기", "percent", "%로 늘리기")));
        }
        if (kind == PassiveEffect.Kind.DAMAGE || kind == PassiveEffect.Kind.TRIGGER) {
            fields.add(Fields.choice("when", "때", null, () -> {
                Map<String, String> whens = new LinkedHashMap<>();
                for (PassiveEffect.When each : PassiveEffect.When.values()) if (each.kind() == kind) whens.put(each.id(), each.displayName());
                return whens;
            }));
        }
        if (kind == PassiveEffect.Kind.BUFF_TIME) fields.add(Fields.choice("buff", "버프", null, stats::getBuffNames));
        if (kind != PassiveEffect.Kind.TRIGGER && kind != PassiveEffect.Kind.SURVIVE) {
            fields.add(Fields.required("value", "크기", "1", unit(kind), REFERENCE));
        }
        fields.add(Fields.decimal("limit", "기준", 0, 1, 0, 10_000, limit(kind)));
        fields.add(Fields.text("chance", "확률(%)", "", "비우면 항상 일어납니다.", REFERENCE));
        fields.add(Fields.text("cooldown", "다시 일어나는 간격(초)", "", REFERENCE));
        return fields;
    }

    private static String unit(PassiveEffect.Kind kind) {
        return switch (kind) {
            case STAT -> "오르는 스탯입니다.";
            case CRIT_REFUND -> "줄어드는 초입니다.";
            case RESET -> "끝날 확률(%)입니다.";
            default -> "단위는 %입니다.";
        };
    }

    private static String limit(PassiveEffect.Kind kind) {
        return switch (kind) {
            case DAMAGE, TRIGGER -> "'때'에 나오는 기준의 값입니다.";
            case HEAL -> "대상의 체력이 이 % 아래일 때만. 0이면 항상";
            case ALLY_GUARD -> "동료가 이 칸 안에 있어야 합니다.";
            case MULTI_REFUND -> "이 수 이상을 맞혀야 합니다.";
            case RESET -> "이 초보다 긴 스킬은 뺍니다.";
            default -> "이 효과에서는 쓰지 않습니다.";
        };
    }

    // ==========================================
    // 고를 수 있는 것
    // ==========================================

    /** 지금 쓰이는 효과와 그 효과를 쓰는 스킬의 이름. */
    private Map<String, String> mythicNames() {
        Map<String, String> result = new TreeMap<>();
        for (SkillDefinition skill : service.registry().all()) {
            if (skill.mythic() != null && !skill.mythic().isEmpty()) result.merge(skill.mythic(), skill.name(), (a, b) -> a);
        }
        return result;
    }

    private static Map<String, String> types() {
        Map<String, String> result = new LinkedHashMap<>();
        for (SkillType type : SkillType.values()) result.put(type.id(), type.displayName());
        return result;
    }

    private static Map<String, String> categories() {
        Map<String, String> result = new LinkedHashMap<>();
        for (SkillCategory category : SkillCategory.values()) result.put(category.id(), category.displayName());
        return result;
    }

    private static Map<String, String> statNames() {
        List<Stat> all = new ArrayList<>(List.of(GeneralStat.values()));
        all.addAll(List.of(DetailStat.values()));
        all.addAll(List.of(DropStat.values()));
        Map<String, String> result = new LinkedHashMap<>();
        for (Stat stat : all) result.put(stat.id(), stat.displayName());
        return result;
    }
}
