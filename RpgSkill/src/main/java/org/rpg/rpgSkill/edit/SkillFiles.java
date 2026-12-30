package org.rpg.rpgSkill.edit;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgCore.settings.Editing;
import org.rpg.rpgCore.settings.Field;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.FileListMenu;
import org.rpg.rpgCore.settings.SettingsPage;
import org.rpg.rpgSkill.player.Settings;
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgSkill.skill.SkillRegistry;
import org.rpg.rpgStat.api.RpgStatApi;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** config.yml과 skills 폴더의 파일들. 스킬은 모든 파일을 합쳐 읽으므로, 하나만 바뀌어도 전체를 다시 만든다. */
public final class SkillFiles {

    private static final String PERMISSION = "rpgskill.admin";

    private final JavaPlugin plugin;
    private final RpgCoreApi core;
    private final SkillService service;
    private final Path folder;
    private final SkillFields fields;
    private final Runnable onReload;
    private final Map<String, ConfigFile> skills = new LinkedHashMap<>();
    private ConfigFile config;
    /** 여러 파일을 읽는 중이면 true. 모두 읽은 뒤에 한 번만 적용해서, 스킬이 잠깐 없어지는 일이 없게 한다. */
    private boolean reading;

    /**
     * @param folder   스킬 파일이 있는 폴더
     * @param onReload 파일을 모두 다시 읽은 뒤에 할 일
     */
    public SkillFiles(JavaPlugin plugin, RpgCoreApi core, SkillService service, RpgStatApi stats, Path folder, Runnable onReload) {
        this.plugin = plugin;
        this.core = core;
        this.service = service;
        this.folder = folder;
        this.fields = new SkillFields(service, stats);
        this.onReload = onReload;
    }

    /**
     * 플러그인이 켜질 때 스킬의 목록만 읽어 둔다.
     *
     * @param defaultLevels 기본 스킬의 배우는 레벨. 배우는 레벨이 없던 때의 파일에 채워 넣는다
     * @throws IOException  스킬 폴더를 읽지 못하면
     */
    public void open(Map<String, Integer> defaultLevels) throws IOException {
        config = core.openConfig(plugin.getDataFolder().toPath().resolve("config.yml"), this::readConfig);
        Map<String, ConfigurationSection> files = new LinkedHashMap<>();
        for (Path path : SkillRegistry.files(folder)) {
            ConfigFile file = core.openConfig(path, (yaml, problems) -> () -> { });
            fillLevels(name(path), file, defaultLevels);
            files.put(name(path), file.get());
        }
        Settings settings = new Settings(config.get(), ignored -> { });
        service.start(settings, SkillRegistry.read(files, settings.defaultMaxLevel, settings.defaultTier, (file, problem) -> { }));
    }

    /** 배우는 레벨이 하나도 없는 파일만 채운다. 관리자가 고친 레벨은 건드리지 않는다. */
    private void fillLevels(String name, ConfigFile file, Map<String, Integer> defaultLevels) {
        Set<String> ids = file.get().getKeys(false);
        if (ids.stream().anyMatch(id -> file.get().contains(id + ".level"))) return;
        List<String> missing = ids.stream().filter(defaultLevels::containsKey).toList();
        if (missing.isEmpty()) return;
        file.change(yaml -> missing.forEach(id -> yaml.set(id + ".level", defaultLevels.get(id))));
        plugin.getLogger().info(name + "의 스킬 " + missing.size() + "개에 배우는 레벨을 넣었습니다.");
    }

    /**
     * 조건까지 읽어 적용하고 설정 창을 등록한다. 다른 모듈이 조건을 모두 등록한 뒤에 부른다.
     *
     * @throws IOException 스킬 폴더를 읽지 못하면
     */
    public void load() throws IOException {
        read().forEach(plugin.getLogger()::warning);
        core.registerSettings(SettingsPage.of(plugin, core, "스킬", Material.ENCHANTED_BOOK, PERMISSION, config, this::reload, fields(),
                "스킬의 수치, 조건, 설명, 스킬 포인트"));
    }

    /**
     * 파일을 모두 다시 읽어 적용한다.
     *
     * @return 잘못 적힌 곳
     * @throws IllegalArgumentException 읽을 수 없는 파일이 있으면. 이때는 아무것도 바뀌지 않는다
     */
    public List<String> reload() {
        try {
            List<String> problems = read();
            onReload.run();
            return problems;
        } catch (IOException e) {
            throw new IllegalArgumentException("스킬 폴더를 읽지 못했습니다: " + e.getMessage(), e);
        }
    }

    private List<String> read() throws IOException {
        List<Path> paths = SkillRegistry.files(folder);
        Set<String> problems = new LinkedHashSet<>();
        reading = true;
        try {
            Map<String, ConfigFile> next = new LinkedHashMap<>();
            for (Path path : paths) {
                String name = name(path);
                ConfigFile known = skills.get(name);
                ConfigFile file = known != null ? known : core.openConfig(path, (yaml, found) -> readSkills(name, yaml, found));
                next.put(name, file);
            }
            skills.clear();
            skills.putAll(next);
            // 다른 파일을 모두 연 뒤에 읽어야 겹치는 스킬을 찾을 수 있다
            for (ConfigFile file : skills.values()) problems.addAll(reload(file));
            problems.addAll(reload(config));
        } finally {
            reading = false;
        }
        apply(config.get(), sources(null, null), null, problems::add).run();
        return List.copyOf(problems);
    }

    private String name(Path path) {
        return folder.relativize(path).toString();
    }

    /** 형식이 깨진 파일은 전에 읽은 내용을 그대로 쓴다. */
    private static List<String> reload(ConfigFile file) {
        try {
            return file.reload();
        } catch (IllegalArgumentException e) {
            return List.of(e.getMessage());
        }
    }

    // ==========================================
    // 읽기
    // ==========================================

    private Runnable readConfig(ConfigurationSection yaml, Consumer<String> problems) {
        new Settings(yaml, problems);
        return () -> {
            if (!reading) apply(yaml, sources(null, null), null, ignored -> { }).run();
        };
    }

    private Runnable readSkills(String name, ConfigurationSection yaml, Consumer<String> problems) {
        Runnable apply = apply(config.get(), sources(name, yaml), name, problems);
        return () -> {
            if (!reading) apply.run();
        };
    }

    /** 지금 읽은 파일들. {@code name}의 내용만 {@code yaml}로 바꾼다. */
    private Map<String, ConfigurationSection> sources(String name, ConfigurationSection yaml) {
        Map<String, ConfigurationSection> result = new LinkedHashMap<>();
        skills.forEach((file, content) -> result.put(file, content.get()));
        if (name != null) result.put(name, yaml);
        return result;
    }

    /** @param only 이 파일의 문제만 알린다. null이면 모두 */
    private Runnable apply(ConfigurationSection configYaml, Map<String, ConfigurationSection> files, String only, Consumer<String> problems) {
        Settings settings = new Settings(configYaml, ignored -> { });
        SkillRegistry registry = SkillRegistry.read(files, settings.defaultMaxLevel, settings.defaultTier, (file, problem) -> {
            if (only == null || only.equals(file)) problems.accept(problem);
        });
        // 직업 플러그인이 없으면 스킬 140개가 같은 이유로 잠기므로 이유마다 한 줄만 알린다
        Set<String> locked = new LinkedHashSet<>();
        Runnable apply = service.prepare(settings, registry, (skill, reason) -> {
            if (only == null || files.get(only).contains(skill)) locked.add("스킬의 조건을 읽지 못해 잠갔습니다: " + reason);
        });
        locked.forEach(problems);
        return apply;
    }

    // ==========================================
    // 창
    // ==========================================

    private List<Field> fields() {
        Editing editing = new Editing(plugin, core, PERMISSION);
        return List.of(
                Fields.link("스킬", Material.ENCHANTED_BOOK, (player, back) -> new FileListMenu(editing, "§8스킬 파일", () -> skills,
                        () -> fields.type(config.get().getInt("default-max-level", 20)), back).open(player),
                        "수치, 조건, 설명을 고치거나 새로 만듭니다.", "비슷한 스킬을 복사하면 쉽습니다."),
                // 줄이면 유저가 쓴 포인트가 바로 사라지므로 잘못 눌러서는 바뀌지 않게 한다
                Fields.typed("points-per-level", "레벨마다 스킬 포인트", 2, 0, 1000, "줄이면 이미 더 많이 쓴 유저는 모두 되돌아갑니다."),
                Fields.integer("default-max-level", "스킬의 최고 레벨", 20, 1, 1000, "최고 레벨을 따로 정하지 않은 스킬에 씁니다."),
                Fields.integer("preview-count", "미리 보여 줄 다음 스킬", 3, 0, 1000, "스킬 창에 나오는, 아직 배우지 않은 스킬의 수입니다."),
                Fields.integer("tier-2-level", "버프가 II단계가 되는 레벨", 10, 2, 1000),
                Fields.integer("tier-3-level", "버프가 III단계가 되는 레벨", 20, 2, 1000),
                Fields.toggle("combat-lock", "전투 중 스킬 바꾸기 막기", true),
                Fields.toggle("number-keys", "번호 키로도 스킬 쓰기", true, "끄면 핫바 3~8번은 재사용 대기만 보여 줍니다."),
                Fields.choices("arrow-weapons", "좌클릭으로 화살을 쏘는 무기", service::weaponTypes, "적지 않으면 활입니다."),
                Fields.decimal("arrows-per-second", "1초에 쏘는 화살", 1, 0.1, 0.1, 10, "공격 속도 스탯만큼 더 빨라집니다."),
                Fields.choices("bolt-weapons", "좌클릭으로 마법 구슬을 쏘는 무기", service::weaponTypes, "적지 않으면 지팡이입니다."),
                Fields.decimal("bolt-range", "마법 구슬이 날아가는 거리", 20, 1, 1, 64),
                Fields.choices("block-weapons", "우클릭으로 막는 무기", service::weaponTypes, "우클릭 칸의 스킬은 숫자 3으로 씁니다.", "적지 않으면 방패입니다."),
                Fields.areas("respec-areas", "포인트를 되돌리는 마을 구역", "없으면 전투 중만 아니면 어디서나 됩니다."),
                Fields.materials("weapon-items", "스킬이 나가는 바닐라 무기", "직업 플러그인이 있으면 직업 무기를 대신 봅니다.", "*_SWORD처럼 적으면 끝이 같은 것을 모두 씁니다."));
    }
}
