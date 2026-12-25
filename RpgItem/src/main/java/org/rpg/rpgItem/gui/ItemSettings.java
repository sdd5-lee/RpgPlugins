package org.rpg.rpgItem.gui;

import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.EntryType;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.SectionListMenu;
import org.rpg.rpgCore.settings.SectionType;
import org.rpg.rpgCore.settings.SettingsPage;
import org.rpg.rpgItem.api.Grade;
import org.rpg.rpgItem.content.CommandText;
import org.rpg.rpgItem.content.EffectDef;
import org.rpg.rpgItem.content.EquipSlot;
import org.rpg.rpgItem.content.Forge;
import org.rpg.rpgItem.content.ItemDef;
import org.rpg.rpgItem.content.RuneTarget;
import org.rpg.rpgItem.content.Trigger;
import org.rpg.rpgItem.edit.AbilityEditor;
import org.rpg.rpgItem.edit.ItemFiles;
import org.rpg.rpgItem.link.Enchants;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.api.Stat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** 등급, 무기 종류, 랜덤 옵션, 준비된 능력, 재료, 룬을 고치는 창. 장비 하나하나는 {@link EquipmentEditMenu}가 맡는다. */
public final class ItemSettings {

    private static final int MAX = 1_000_000;
    private static final Map<String, String> COLORS = Fields.options("&f", "§f하양", "&7", "§7회색", "&8", "§8어두운 회색", "&0", "§0검정",
            "&a", "§a연두", "&2", "§2초록", "&b", "§b하늘", "&3", "§3청록", "&9", "§9파랑", "&1", "§1남색", "&5", "§5보라", "&d", "§d분홍",
            "&c", "§c빨강", "&4", "§4어두운 빨강", "&e", "§e노랑", "&6", "§6주황");

    private final Menus menus;
    private final ItemFiles files;
    private final RpgStatApi stats;
    private final Enchants enchants;

    /** @param enchants UtilityCore가 없으면 null */
    public ItemSettings(Menus menus, ItemFiles files, RpgStatApi stats, Enchants enchants) {
        this.menus = menus;
        this.files = files;
        this.stats = stats;
        this.enchants = enchants;
    }

    public SettingsPage page() {
        return SettingsPage.of(menus.plugin(), menus.core(), "장비", Material.DIAMOND_SWORD, Menus.PERMISSION, files.file(ItemFiles.CONFIG), files::reload,
                List.of(
                        Fields.link("장비", Material.DIAMOND_SWORD, (player, back) -> menus.equipmentList(player), "스탯, 능력, 모양을 고칩니다.", "새로 만들기: /장비관리 생성 <이름>"),
                        Fields.link("제작법", Material.CRAFTING_TABLE, (player, back) -> menus.recipeList(player), "재료, 결과, 제작비, 장소를 고칩니다."),
                        list("준비된 능력", Material.ENCHANTED_BOOK, ItemFiles.EFFECTS, effect(), "장비에 골라 넣는 능력입니다."),
                        list("랜덤 옵션", Material.AMETHYST_CLUSTER, ItemFiles.OPTIONS, option(), "제작하거나 주웠을 때 붙는 옵션입니다."),
                        list("재료", Material.LEATHER, ItemFiles.MATERIALS, material(), "인챈트나 이름이 붙은 아이템 그대로 쓰려면 /장비관리 재료등록"),
                        list("룬", Material.PRISMARINE_CRYSTALS, ItemFiles.RUNES, rune(), "룬 하나마다 I부터 V까지 생깁니다."),
                        Fields.entries("grades", "등급", Material.NETHER_STAR, grade(), "이름, 옵션 수, 룬 칸, 분해 보상"),
                        Fields.entries("weapon-types", "무기 종류", Material.IRON_SWORD, weaponType(), "공격 속도와 피해 종류"),
                        Fields.texts("forges", "제작하는 곳", "유저가 /제작 <장소>로 직접 열려면", "rpgitem.forge.<장소> 권한이 필요합니다."),
                        Fields.texts("exchange-forges", "조각을 교환하는 곳", "장소를 직접 정한 제작법만 나옵니다."),
                        Fields.integer("shard-exchange-amount", "교환에 쓰는 보스 조각", 10, 1, 9999, "/제작관리 조각교환으로 새로 만들 때 씁니다."),
                        Fields.decimal("option-roll-min", "랜덤 옵션의 최솟값", 0.5, 0.05, 0, 1, "0.5면 최댓값의 50%부터 100%까지 나옵니다."),
                        Fields.decimal("ranged-melee-multiplier", "활로 직접 때릴 때의 피해 배율", 0.3, 0.05, 0, 1),
                        Fields.decimal("dismantle-recipe-rate", "분해할 때 돌려주는 재료 비율", 0.2, 0.05, 0, 1, "재료로 쓴 장비와 보스 조각은 돌려주지 않습니다."),
                        Fields.decimal("click-range", "클릭 능력이 대상을 찾는 거리(칸)", 10, 1, 1, 100),
                        Fields.decimal("command-min-cooldown", "명령어 능력의 가장 짧은 재사용 대기(초)", 1, 0.5, 0, 3600, "명령어가 한꺼번에 쏟아지는 것을 막습니다."),
                        Fields.toggle("log-commands", "장비가 실행한 명령어를 로그에 남기기", true)),
                "등급, 무기 종류, 능력, 옵션, 재료, 룬, 제작법");
    }

    private Field list(String name, Material icon, String file, SectionType type, String... help) {
        return Fields.link(name, icon, (player, back) -> new SectionListMenu(menus.editing(), "§8" + name, files.file(file), type, back).open(player), help);
    }

    // ==========================================
    // 등급과 무기 종류
    // ==========================================

    private SectionType grade() {
        List<Field> fields = List.of(
                Fields.required("name", "이름", "일반"),
                Fields.suggest("color", "색", "&f", () -> COLORS),
                Fields.integer("options", "랜덤 옵션 수", 0, 0, 20),
                Fields.decimal("option-multiplier", "옵션 수치 배율", 1, 0.05, 0, 100),
                Fields.integer("rune-slots", "룬 칸 수", 0, 0, 9),
                Fields.choices("forges", "만들 수 있는 곳", this::forges),
                Fields.decimal("dismantle.money", "분해하면 받는 돈", 0, 5, 0, MAX),
                Fields.decimal("dismantle.money-per-level", "아이템 레벨마다 더 받는 돈", 0, 0.5, 0, MAX));
        return new SectionType("등급", (id, now) -> Menu.button(Material.NETHER_STAR,
                now.getString("color", "&f").replace('&', '§') + now.getString("name", id), Fields.summary(fields, now)), fields, null);
    }

    private Map<String, String> forges() {
        return names(menus.content().get().forges().values().stream().filter(forge -> !forge.exchange()), Forge::name, Forge::name);
    }

    private SectionType weaponType() {
        List<Field> fields = List.of(
                Fields.required("name", "이름", "새 무기"),
                Fields.optional("attack-speed", "1초에 휘두르는 횟수", 0.1, 0, 20, "바탕 아이템 그대로"),
                damageKind("damage-kind", "기본 공격의 피해", "physical", Map.of()),
                Fields.toggle("ranged", "활처럼 쏘는 무기", false));
        return new SectionType("무기 종류", (id, now) -> Menu.button(Material.IRON_SWORD, "§f" + now.getString("name", id), Fields.summary(fields, now)),
                fields, draft -> draft.set("name", "새 무기"), "§7직업과 스킬의 무기 설정에 이 이름이 있으면 함께 고쳐야 합니다.");
    }

    private static Field damageKind(String path, String name, String fallback, Map<String, String> more) {
        Map<String, String> kinds = new LinkedHashMap<>(more);
        kinds.put("physical", "물리");
        kinds.put("magic", "마법");
        return Fields.choice(path, name, fallback, () -> kinds);
    }

    // ==========================================
    // 랜덤 옵션
    // ==========================================

    private SectionType option() {
        List<Field> fields = List.of(
                Fields.choice("stat", "스탯", null, Stat::names),
                Fields.choice("type", "올리는 방법", "flat", () -> Fields.options("flat", "더하기", "percent", "%로 늘리기")),
                Fields.decimal("base", "기본 최댓값", 0, 1, 0, MAX, "최댓값 = (기본 + 레벨마다 x 아이템 레벨)", "x 등급의 옵션 수치 배율"),
                Fields.decimal("per-level", "아이템 레벨마다", 0, 0.1, 0, MAX),
                Fields.decimal("weight", "나올 비중", 1, 1, 0.01, MAX, "클수록 잘 나옵니다."),
                Fields.choice("min-grade", "나오기 시작하는 등급", Grade.COMMON.id(), this::grades),
                Fields.choicesOrAll("slots", "붙는 부위", ItemSettings::slots));
        return new SectionType("랜덤 옵션", (id, now) -> Menu.button(Material.AMETHYST_CLUSTER,
                "§9" + Stat.names().getOrDefault(now.getString("stat", ""), id), Fields.summary(fields, now)), fields, draft -> {
            draft.set("stat", Stat.names().keySet().iterator().next());
            draft.set("base", 1);
        }, "§7유저의 장비에 이미 붙은 이 옵션도 효과가 없어집니다.");
    }

    private Map<String, String> grades() {
        return names(Stream.of(Grade.values()), Grade::id, grade -> menus.content().get().rule(grade).name());
    }

    private static Map<String, String> slots() {
        return names(Stream.of(EquipSlot.values()), EquipSlot::id, EquipSlot::displayName);
    }

    // ==========================================
    // 재료와 룬
    // ==========================================

    private SectionType material() {
        return new SectionType("재료", (id, now) -> look(id, now), List.of(
                Fields.required("name", "이름", "새 재료"),
                Fields.material("material", "모양", Material.PAPER),
                Fields.choice("grade", "등급", Grade.COMMON.id(), this::grades),
                Fields.lines("lore", "설명"),
                Fields.toggle("glow", "반짝임", false),
                model(),
                Fields.toggle("boss-shard", "보스 조각", false, "켜면 제작이나 분해로는 얻을 수 없고", "/제작관리 조각교환에 쓸 수 있습니다.")),
                draft -> {
                    draft.set("name", "새 재료");
                    draft.set("material", Material.PAPER.name());
                }, "§7유저가 가진 것은 재료로 쓸 수 없게 됩니다.");
    }

    private SectionType rune() {
        return new SectionType("룬", (id, now) -> look(ItemDef.Rune.id(id, 1), now), List.of(
                Fields.required("name", "이름", "새 룬", "뒤에 I부터 V까지 붙습니다."),
                Fields.material("material", "모양", Material.AMETHYST_SHARD),
                Fields.lines("lore", "설명"),
                Fields.toggle("glow", "반짝임", false),
                model(),
                enchant(RuneTarget.MELEE), enchant(RuneTarget.RANGED), enchant(RuneTarget.ARMOR),
                Fields.choicesOrAll("armor-slots", "방어구에서 넣을 수 있는 부위", ItemSettings::slots)),
                draft -> {
                    draft.set("name", "새 룬");
                    draft.set("material", Material.AMETHYST_SHARD.name());
                    draft.set("enchants." + RuneTarget.MELEE.id(), enchantNames().keySet().stream().findFirst()
                            .orElseThrow(() -> new IllegalArgumentException("UtilityCore가 없어서 룬을 만들 수 없습니다.")));
                }, "§7유저가 가진 룬은 쓸 수 없게 됩니다.");
    }

    private Field enchant(RuneTarget target) {
        return Fields.suggest("enchants." + target.id(), target.displayName() + "에 넣으면", "", this::enchantNames,
                "룬의 단계가 인챈트의 레벨이 됩니다.", "비우면 여기에 넣을 수 없습니다.", "이미 넣은 룬의 인챈트는 바뀌지 않습니다.");
    }

    private Map<String, String> enchantNames() {
        return enchants == null ? Map.of() : enchants.all();
    }

    private static Field model() {
        return Fields.text("model", "리소스팩 모델", "", "예: myserver:ruby");
    }

    /** 유저가 보는 모습 그대로. 잘못 적어 쓰지 않는 항목이면 이유 대신 이름만 보여 준다. */
    private ItemStack look(String itemId, ConfigurationSection now) {
        ItemDef def = menus.content().get().item(itemId);
        if (def != null) return menus.items().sample(def);
        return Menu.button(Material.BARRIER, "§c" + now.getString("name", itemId), List.of("§c잘못 적혀 있어서 쓰지 않습니다."));
    }

    // ==========================================
    // 능력
    // ==========================================

    private SectionType effect() {
        return new SectionType("능력", (id, now) -> {
            EffectDef effect = menus.content().get().effects().get(id);
            return effect != null ? AbilityListMenu.icon(effect, List.of())
                    : Menu.button(Material.BARRIER, "§c" + now.getString("name", id), List.of("§c잘못 적혀 있어서 쓰지 않습니다."));
        }, List.of(
                Fields.required("name", "이름", "새 능력"),
                Fields.lines("description", "설명", "비워 두면 수치에 맞춰 저절로 씁니다."),
                Fields.choice("trigger", "발동하는 때", Trigger.HIT.id(), () -> names(Stream.of(Trigger.values()), Trigger::id, Trigger::phrase)),
                Fields.typedList("actions", "하는 일", Material.BLAZE_POWDER, "하는 일", this::actions, "하나는 있어야 합니다."),
                Fields.decimal("chance", "발동 확률(%)", 100, 5, 0, 100),
                Fields.decimal("cooldown", "재사용 대기(초)", 0, 1, 0, MAX),
                Fields.decimal("self-health-below", "자신의 체력이 이 % 이하일 때만", 100, 5, 0, 100, "100이면 언제나"),
                Fields.decimal("target-health-below", "대상의 체력이 이 % 이하일 때만", 100, 5, 0, 100, "100이면 언제나")),
                draft -> {
                    draft.set("name", "새 능력");
                    draft.set("trigger", Trigger.HIT.id());
                    draft.set("actions", List.of(Map.of("type", "damage", "power", 50)));
                }, "§7장비가 쓰고 있으면 지울 수 없습니다.").guarded(now -> hasCommand(now) ? AbilityEditor.COMMAND_PERMISSION : null);
    }

    private static boolean hasCommand(ConfigurationSection effect) {
        return effect.getMapList("actions").stream().anyMatch(action -> "command".equals(action.get("type")));
    }

    private List<EntryType> actions() {
        Field target = Fields.choice("target", "받는 쪽", "self", () -> Fields.options("self", "자신", "target", "대상"));
        return List.of(
                EntryType.of("damage", "피해", Material.IRON_SWORD,
                        Fields.decimal("power", "공격력의 %", 50, 10, 1, MAX),
                        damageKind("kind", "피해 종류", "", Map.of("", "공격력이 높은 쪽")),
                        Fields.decimal("radius", "범위(칸)", 0, 0.5, 0, 50, "0이면 대상 하나에게만"),
                        Fields.choice("center", "범위의 중심", "target", () -> Fields.options("target", "대상. 대상은 빼고 주변만", "self", "자신"))),
                EntryType.of("buff", "버프나 디버프", Material.POTION,
                        Fields.choice("buff", "효과", null, stats::getBuffNames),
                        Fields.integer("tier", "단계", 1, 1, 3),
                        Fields.decimal("seconds", "시간(초)", 0, 1, 0, 3600, "0이면 효과의 기본 시간"), target),
                EntryType.of("heal", "회복", Material.GLISTERING_MELON_SLICE, Fields.decimal("percent", "최대 체력의 %", 5, 1, 0.1, 100)),
                EntryType.of("push", "밀어내기", Material.PISTON, Fields.decimal("power", "세기", 1, 0.1, -10, 10, "음수면 끌어당깁니다.")),
                EntryType.of("command", "명령어 실행", Material.COMMAND_BLOCK,
                        Fields.required("command", "명령어", "say {player}", "맨 앞의 / 없이 적습니다.", "자리 표시: " + String.join(" ", CommandText.PLACEHOLDERS)),
                        Fields.choice("as", "실행하는 권한", "player", () -> Fields.options("player", "장비를 쓴 유저", "console", "§c콘솔")))
                        .withPermission(AbilityEditor.COMMAND_PERMISSION),
                EntryType.of("mark", "다음 스킬 강화", Material.ECHO_SHARD,
                        Fields.suggest("mark", "표시", null, () -> Fields.options("skill-echo", "다음 스킬이 한 번 더",
                                "skill-echo-attack", "다음 공격 스킬이 한 번 더", "skill-echo-heal", "다음 치유 스킬이 한 번 더")),
                        Fields.decimal("seconds", "남아 있는 시간(초)", 10, 1, 0.5, 3600)),
                EntryType.of("lightning", "번개 모양", Material.LIGHTNING_ROD),
                EntryType.of("sound", "소리", Material.NOTE_BLOCK,
                        Fields.required("sound", "소리 이름", "minecraft:entity.player.levelup", "/playsound에 쓰는 이름입니다."),
                        Fields.decimal("volume", "크기", 1, 0.1, 0, 10),
                        Fields.decimal("pitch", "높이", 1, 0.1, 0.5, 2)),
                EntryType.of("particle", "파티클", Material.FIREWORK_ROCKET,
                        Fields.choice("particle", "모양", null, ItemSettings::particles),
                        Fields.integer("count", "개수", 20, 1, 500)));
    }

    /** 색이나 블록을 함께 정해야 하는 파티클은 뺀다. */
    private static Map<String, String> particles() {
        return names(Stream.of(Particle.values()).filter(particle -> particle.getDataType() == Void.class),
                Particle::name, particle -> particle.name().toLowerCase(Locale.ROOT));
    }

    private static <T> Map<String, String> names(Stream<T> all, Function<T, String> id, Function<T, String> name) {
        return all.collect(Collectors.toMap(id, name, (first, second) -> first, LinkedHashMap::new));
    }
}
