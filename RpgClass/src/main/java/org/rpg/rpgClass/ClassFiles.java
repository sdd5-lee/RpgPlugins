package org.rpg.rpgClass;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgClass.core.ClassConfig;
import org.rpg.rpgClass.core.ClassDefinition;
import org.rpg.rpgClass.core.ClassService;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.menu.Menu;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgCore.settings.EntryKind;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.SectionListMenu;
import org.rpg.rpgCore.settings.SectionType;
import org.rpg.rpgCore.settings.SettingsPage;
import org.rpg.rpgItem.api.RpgItemApi;
import org.rpg.rpgStat.api.DetailStat;
import org.rpg.rpgStat.api.GeneralStat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** config.yml과 classes.yml을 읽고, 게임 안에서 고치는 창을 만든다. 두 파일은 서로 맞아야 하므로 늘 함께 검사한다. */
final class ClassFiles {

    private static final String PERMISSION = "rpgclass.admin";
    private static final int MAX_LEVEL = 1000;

    private final JavaPlugin plugin;
    private final RpgCoreApi core;
    private final ClassService service;
    private final RpgItemApi items;
    private ConfigFile rules;
    private ConfigFile classes;

    /** @param items RpgItem이 없으면 null */
    ClassFiles(JavaPlugin plugin, RpgCoreApi core, ClassService service, RpgItemApi items) {
        this.plugin = plugin;
        this.core = core;
        this.service = service;
        this.items = items;
    }

    /** 다른 모듈이 조건과 보상을 모두 등록한 뒤에 부른다. */
    void load() {
        Path folder = plugin.getDataFolder().toPath();
        addShields(core.openConfig(folder.resolve("classes.yml"), (yaml, problems) -> () -> { }));
        classes = core.openConfig(folder.resolve("classes.yml"), (yaml, problems) -> read(rules == null ? null : rules.get(), yaml, problems));
        rules = core.openConfig(folder.resolve("config.yml"), (yaml, problems) -> read(yaml, classes.get(), problems));
        reload().forEach(plugin.getLogger()::warning);
        core.registerSettings(SettingsPage.of(plugin, core, "직업, 전직", Material.GOLDEN_HELMET, PERMISSION, rules, this::reload, fields(),
                "직업의 이름과 보너스, 전직 조건, 마을 구역"));
    }

    /** 방패가 왼손의 보조 장비이던 때의 수호자에 방패를 무기로 넣는다. 무기 글자가 처음 값 그대로일 때만 한다. */
    private void addShields(ConfigFile file) {
        for (String id : file.get().getKeys(false)) {
            ConfigurationSection now = file.get().getConfigurationSection(id);
            if (now == null || !"창과 방패".equals(now.getString("weapon-name")) || !now.getStringList("weapon-types").equals(List.of("spear"))) continue;
            file.change(yaml -> {
                yaml.set(id + ".weapon-name", "창, 방패");
                yaml.set(id + ".weapon-types", List.of("spear", "shield"));
                List<String> vanilla = new ArrayList<>(yaml.getStringList(id + ".vanilla-weapons"));
                if (!vanilla.contains("SHIELD")) vanilla.add("SHIELD");
                yaml.set(id + ".vanilla-weapons", vanilla);
            });
            plugin.getLogger().info("classes.yml의 " + id + "에 방패를 직업 무기로 넣었습니다.");
        }
    }

    /**
     * 두 파일을 다시 읽어 적용한다.
     *
     * @return 잘못 적힌 곳
     * @throws IllegalArgumentException 파일의 형식이 깨졌으면
     */
    List<String> reload() {
        classes.reload();
        return rules.reload();
    }

    private Runnable read(ConfigurationSection rulesYaml, ConfigurationSection classYaml, Consumer<String> problems) {
        if (rulesYaml == null) return () -> { };
        ClassConfig next;
        try {
            next = new ClassConfig(rulesYaml, classYaml);
        } catch (IllegalArgumentException e) {
            problems.accept(e.getMessage());
            return () -> { }; // 전의 설정을 그대로 쓴다
        }
        return service.prepare(next, problems);
    }

    static Map<String, String> names(ClassService service) {
        Map<String, String> result = new LinkedHashMap<>();
        for (ClassDefinition definition : service.config().classes()) result.put(definition.id(), definition.name());
        return result;
    }

    // ==========================================
    // 창
    // ==========================================

    private List<Field> fields() {
        Editing editing = new Editing(plugin, core, PERMISSION);
        SectionType type = classType();
        return List.of(
                Fields.link("직업", Material.IRON_SWORD, (player, back) -> new SectionListMenu(editing, "§8직업", classes, type, back).open(player),
                        "이름, 그림, 특화 스탯, 무기, 첫 보상", "최대 " + ClassConfig.MAX_CLASSES + "개까지 넣을 수 있습니다."),
                Fields.entries("stages", "전직 단계", Material.NETHER_STAR, stageType(), "2차 전직부터의 레벨과 조건입니다."),
                Fields.areas("town-areas", "마을 구역", "직업을 바꿀 수 있는 곳입니다.", "없으면 어디서나 됩니다."),
                Fields.integer("free-change-max-level", "변경권 없이 바꾸는 최대 레벨", 29, 0, MAX_LEVEL, "전직하지 않은 유저만 해당합니다."));
    }

    private static SectionType stageType() {
        List<Field> fields = List.of(
                Fields.integer("level", "필요한 레벨", 1, 1, MAX_LEVEL),
                Fields.entryList("conditions", "조건", EntryKind.CONDITION, List.of(Fields.text("text", "화면에 보일 문구", "", "비우면 조건이 스스로 설명합니다.")),
                        "글자에 {class}를 넣으면 직업의 id로 바뀝니다."),
                Fields.toggle("auto", "조건을 채우면 바로 전직", false),
                Fields.toggle("ascend", "전직하면서 초월", false, "필요한 레벨이 일반 최고 레벨과 같아야 합니다."),
                Fields.text("broadcast", "모두에게 알릴 문구", "", "{player}와 {title}을 쓸 수 있습니다."));
        return new SectionType("단계", (id, now) -> Menu.button(Material.NETHER_STAR, "§b" + id + "차 전직", Fields.summary(fields, now)), fields, draft ->
                draft.set("level", 1), "§7이미 이 단계인 유저는 아래 단계로 보입니다.", "§7단계 번호는 2부터 이어져야 합니다.");
    }

    private SectionType classType() {
        List<Field> bonus = new ArrayList<>();
        for (DetailStat stat : DetailStat.values()) {
            bonus.add(Fields.optional(stat.id(), stat.displayName(), 0.05, 0, 1000, "오르지 않음", "특화 스탯 1포인트에 오르는 값입니다."));
        }
        List<Field> fields = List.of(
                Fields.lines("titles", "단계마다의 이름", "첫 번째가 직업의 이름입니다.", "모자라면 마지막 이름을 씁니다."),
                Fields.material("icon", "그림", Material.IRON_SWORD),
                Fields.lines("description", "설명"),
                Fields.text("damage", "피해 종류 글자", "-", "화면에만 보입니다."),
                Fields.choice("stat", "특화 스탯", null, ClassFiles::generalStats),
                Fields.choice("next-stat", "두 번째 추천 스탯", "", ClassFiles::nextStats, "스탯 창과 직업 고르는 창에 보입니다."),
                Fields.page("bonus", "특화 스탯 보너스", Material.NETHER_STAR, bonus),
                Fields.text("weapon-name", "무기 글자", "-", "화면에만 보입니다."),
                Fields.choices("weapon-types", "쓸 수 있는 RPG 무기", () -> items == null ? Map.of() : items.getWeaponTypes()),
                Fields.materials("vanilla-weapons", "쓸 수 있는 바닐라 무기", "*_SWORD처럼 적으면 끝이 같은 것을 모두 씁니다."),
                Fields.rewards("first-rewards", "처음 골랐을 때의 보상", "유저마다 한 번만 줍니다.", "RPG 무기는 직업무기 얻기권으로 다시 받고,", "팔거나 버릴 수 없으며 직업을 바꾸면 사라집니다."));
        return new SectionType("직업", (id, now) -> {
            Material icon = Material.matchMaterial(now.getString("icon", ""));
            List<String> titles = now.getStringList("titles");
            return Menu.button(icon == null || !icon.isItem() ? Material.BARRIER : icon, "§b" + (titles.isEmpty() ? id : titles.getFirst()), Fields.summary(fields, now));
        }, fields, draft -> {
            draft.set("titles", List.of("새 직업"));
            draft.set("icon", Material.IRON_SWORD.name());
            draft.set("stat", GeneralStat.STRENGTH.id());
        }, "§7이 직업인 유저는 직업이 없는 것으로 보입니다.", "§7같은 이름으로 다시 만들면 돌아옵니다.");
    }

    private static Map<String, String> nextStats() {
        Map<String, String> result = new LinkedHashMap<>();
        result.put("", "저절로 고르기");
        result.putAll(generalStats());
        return result;
    }

    private static Map<String, String> generalStats() {
        Map<String, String> result = new LinkedHashMap<>();
        for (GeneralStat stat : GeneralStat.values()) result.put(stat.id(), stat.displayName());
        return result;
    }
}
