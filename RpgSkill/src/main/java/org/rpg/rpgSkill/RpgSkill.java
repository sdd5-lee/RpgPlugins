package org.rpg.rpgSkill;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.teamPlugin.api.PartyApi;
import org.rpg.rpgCore.api.Condition;
import org.rpg.rpgCore.api.Reward;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.EntryType;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgSkill.edit.SkillFiles;
import org.rpg.rpgItem.api.RpgItemApi;
import org.rpg.rpgSkill.api.RpgSkillApi;
import org.rpg.rpgSkill.cast.SkillActions;
import org.rpg.rpgSkill.cast.SkillEngine;
import org.rpg.rpgSkill.cast.Targets;
import org.rpg.rpgSkill.cast.TimedEffects;
import org.rpg.rpgSkill.command.SkillAdminCommand;
import org.rpg.rpgSkill.command.SkillCommand;
import org.rpg.rpgSkill.combat.BasicAttacks;
import org.rpg.rpgSkill.hotbar.HotbarListener;
import org.rpg.rpgSkill.hotbar.KeyListener;
import org.rpg.rpgSkill.item.SkillBooks;
import org.rpg.rpgSkill.link.ItemLink;
import org.rpg.rpgSkill.link.PartyAllies;
import org.rpg.rpgSkill.link.RpgItemLink;
import org.rpg.rpgSkill.listener.CombatListener;
import org.rpg.rpgSkill.listener.PlayerListener;
import org.rpg.rpgSkill.mythic.MythicEngine;
import org.rpg.rpgSkill.mythic.SkillPack;
import org.rpg.rpgSkill.motion.Motion;
import org.rpg.rpgSkill.motion.WeaponMotions;
import org.rpg.rpgSkill.player.SkillService;
import org.rpg.rpgSkill.skill.SkillCategory;
import org.rpg.rpgSkill.skill.SkillDefinition;
import org.rpg.rpgStat.api.RpgStatApi;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.logging.Level;

/** 스킬 배우기, 등록, 강화, 시전. */
public final class RpgSkill extends JavaPlugin {

    /** 기본 스킬 파일. skills와 mythic 폴더에 같은 이름으로 들어 있다. */
    private Motion motion;
    private static final List<String> BUNDLED = List.of("warrior", "archer", "mage", "guardian", "priest", "common");
    private static final int SECOND = 20;

    private RpgStatApi stats;
    private SkillFiles files;
    private SkillService service;
    private TimedEffects effects;
    private PlayerListener players;
    private MythicEngine mythic;
    /** 이번에 기본 효과 파일을 새로 넣었는지. */
    private boolean effectsInstalled;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        stats = getServer().getServicesManager().load(RpgStatApi.class);
        RpgCoreApi core = getServer().getServicesManager().load(RpgCoreApi.class);
        if (stats == null || core == null) {
            getLogger().severe("RpgStat이나 RpgCore가 켜지지 않아 플러그인을 끕니다.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        ItemLink items = connectItems();
        Targets targets = new Targets();
        connectParty(targets);
        service = new SkillService(this, core, stats, targets, items);
        files = new SkillFiles(this, core, service, stats, skillFolder(), this::reportMissing);
        try {
            installSkills();
            files.open(defaultLevels());
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "스킬 파일을 읽지 못해 플러그인을 끕니다.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        effects = new TimedEffects(stats);
        CombatListener combat = new CombatListener(this, stats, effects, targets, items);
        motion = new Motion(this);
        SkillActions actions = new SkillActions(this, stats, targets, effects, combat, motion);
        combat.connect(service, actions);
        SkillEngine engine = connectMythic(actions);
        actions.setEngine(engine);
        service.setEngine(engine);
        getServer().getServicesManager().register(RpgSkillApi.class, service, this, ServicePriority.Normal);

        HotbarListener hotbar = new HotbarListener(this, service);
        service.setChangeListener(hotbar::update);
        BasicAttacks basics = new BasicAttacks(stats, service, new WeaponMotions(motion));
        KeyListener keys = new KeyListener(this, service, hotbar, basics);
        keys.replaceMelee();
        players = new PlayerListener(this, service, hotbar, effects, combat, player -> {
            keys.forget(player);
            basics.forget(player);
        });
        SkillBooks books = new SkillBooks(this, service);
        registerCore(core, books);
        getServer().getPluginManager().registerEvents(combat, this);
        getServer().getPluginManager().registerEvents(hotbar, this);
        getServer().getPluginManager().registerEvents(keys, this);
        getServer().getPluginManager().registerEvents(players, this);
        getServer().getPluginManager().registerEvents(books, this);
        register("스킬", new SkillCommand(this, service));
        register("스킬관리", new SkillAdminCommand(service, this::reload, player -> core.openSettings(player, getName())));

        // 직업 같은 조건을 다른 모듈이 모두 등록한 뒤에 읽는다
        Bukkit.getScheduler().runTask(this, () -> {
            try {
                files.load();
            } catch (IOException e) {
                getLogger().log(Level.SEVERE, "스킬 파일을 읽지 못해 플러그인을 끕니다.", e);
                getServer().getPluginManager().disablePlugin(this);
                return;
            }
            Bukkit.getOnlinePlayers().forEach(players::join);
            getLogger().info("스킬 " + service.registry().all().size() + "개를 불러왔습니다.");
            // MythicMobs는 처음에 모르던 부품을 첫 틱에 다시 찾으므로 그 뒤에 확인한다
            if (mythic != null) Bukkit.getScheduler().runTaskLater(this, this::checkMythic, SECOND);
        });
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            effects.tick();
            keys.tick();
            basics.tick();
        }, 1, 1);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (service.isLoaded(player)) service.refresh(player);
            }
        }, SECOND, SECOND);
    }

    @Override
    public void onDisable() {
        if (players == null) return;
        Bukkit.getOnlinePlayers().forEach(players::quit);
        effects.clearAll();
        motion.clear();
    }

    // ==========================================
    // 스킬 파일
    // ==========================================

    private Path skillFolder() {
        return getDataFolder().toPath().resolve("skills");
    }

    /** 폴더가 없을 때만 기본 스킬을 넣는다. 지운 파일이 다시 생기지 않는다. */
    private void installSkills() throws IOException {
        if (Files.isDirectory(skillFolder())) return;
        for (String name : BUNDLED) SkillPack.copy(this, "skills/" + name + ".yml", skillFolder().resolve(name + ".yml"));
    }

    /** 기본 스킬 파일에 적힌 배우는 레벨. */
    private Map<String, Integer> defaultLevels() throws IOException {
        Map<String, Integer> levels = new HashMap<>();
        for (String name : BUNDLED) {
            try (Reader reader = Objects.requireNonNull(getTextResource("skills/" + name + ".yml"))) {
                YamlConfiguration yaml = YamlConfiguration.loadConfiguration(reader);
                for (String id : yaml.getKeys(false)) {
                    if (yaml.contains(id + ".level")) levels.put(id, yaml.getInt(id + ".level"));
                }
            }
        }
        return levels;
    }

    private String reload() {
        List<String> problems;
        try {
            problems = files.reload();
        } catch (IllegalArgumentException e) {
            return "§c그대로 두었습니다. " + e.getMessage();
        }
        problems.forEach(getLogger()::warning);
        String result = "스킬 " + service.registry().all().size() + "개를 다시 읽었습니다. 효과 파일을 고쳤으면 /mm reload도 해 주세요.";
        return problems.isEmpty() ? result : result + "\n§c" + String.join("\n§c", problems);
    }

    private ItemLink connectItems() {
        if (!getServer().getPluginManager().isPluginEnabled("RpgItem")) return ItemLink.NONE;
        RpgItemApi api = getServer().getServicesManager().load(RpgItemApi.class);
        return api == null ? ItemLink.NONE : new RpgItemLink(api);
    }

    /** 파티 플러그인이 없으면 주변의 모든 유저가 동료다. */
    private void connectParty(Targets targets) {
        if (!getServer().getPluginManager().isPluginEnabled("TeamPlugin")) return;
        PartyApi api = getServer().getServicesManager().load(PartyApi.class);
        if (api != null) targets.setAllyCheck(new PartyAllies(api));
    }

    // ==========================================
    // MythicMobs
    // ==========================================

    private SkillEngine connectMythic(SkillActions actions) {
        var plugin = getServer().getPluginManager().getPlugin("MythicMobs");
        if (plugin == null || !plugin.isEnabled()) {
            getLogger().warning("MythicMobs가 없어서 스킬을 시전할 수 없습니다. 배우기와 등록은 됩니다.");
            return SkillEngine.NONE;
        }
        try {
            effectsInstalled = SkillPack.install(this, plugin.getDataFolder().toPath(), BUNDLED.stream().map(name -> name + ".skill.yml").toList());
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "기본 스킬 효과를 MythicMobs 폴더에 넣지 못했습니다.", e);
        }
        mythic = new MythicEngine(actions);
        getServer().getPluginManager().registerEvents(mythic, this);
        return mythic;
    }

    /** MythicMobs는 우리보다 먼저 켜지면서 파일을 읽는다. 방금 넣은 효과 파일이 있으면 모르므로 한 번 다시 읽게 한다. */
    private void checkMythic() {
        if (!effectsInstalled && mythic.registered() > 0) {
            reportMissing();
            return;
        }
        getLogger().info("스킬 효과를 등록하려고 MythicMobs의 설정을 한 번 다시 읽습니다.");
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "mythicmobs reload");
        Bukkit.getScheduler().runTaskLater(this, this::reportMissing, 5 * SECOND);
    }

    private void reportMissing() {
        if (mythic == null) return;
        List<String> missing = service.registry().mythicNames().stream().filter(name -> !mythic.exists(name)).sorted().toList();
        if (!missing.isEmpty()) getLogger().warning("MythicMobs에 없는 스킬 " + missing.size() + "개: " + String.join(", ", missing));
        if (mythic.registered() == 0) getLogger().warning("MythicMobs가 rpghit 같은 스킬 부품을 읽지 않았습니다. /mm reload를 해 보세요.");
    }

    // ==========================================
    // RpgCore
    // ==========================================

    private void registerCore(RpgCoreApi core, SkillBooks books) {
        core.registerItems("rpgskill", books);
        core.registerCondition(EntryType.of("skill", "스킬", Material.ENCHANTED_BOOK,
                Fields.choice("skill", "스킬", null, () -> skillNames(skill -> true)),
                Fields.integer("level", "스킬 레벨", 1, 1, 1000, "이 레벨 이상이어야 합니다.")), entry -> {
            SkillDefinition skill = requireSkill(entry.text("skill"));
            int level = entry.has("level") ? entry.amount("level", 1) : 1;
            return new Condition() {
                @Override
                public boolean test(Player player) {
                    return service.getSkillLevel(player, skill.id()) >= level;
                }

                @Override
                public String describe(Player player) {
                    // 히든 스킬의 이름은 얻기 전까지 알려 주지 않는다
                    boolean secret = skill.category() == SkillCategory.HIDDEN && !service.hasSkill(player, skill.id());
                    return secret ? "아직 알 수 없는 조건" : "스킬 " + skill.name() + " " + level + "레벨 이상 (지금 " + service.getSkillLevel(player, skill.id()) + ")";
                }
            };
        });
        core.registerReward(EntryType.of("skill", "스킬", Material.ENCHANTED_BOOK,
                Fields.choice("skill", "스킬", null, () -> skillNames(skill -> !skill.auto()), "저절로 열리는 스킬은 나오지 않습니다.")), entry -> {
            SkillDefinition skill = requireSkill(entry.text("skill"));
            if (skill.auto()) throw new IllegalArgumentException("조건을 채우면 저절로 열리는 스킬은 보상으로 줄 수 없습니다: " + skill.id());
            return new Reward() {
                @Override
                public void give(Player player, Context context) {
                    if (service.isLearned(player, skill.id())) player.sendMessage("§e[스킬] §f이미 배운 스킬입니다: " + skill.name());
                    else if (!service.grantSkill(player, skill.id())) throw new IllegalStateException("스킬을 줄 수 없습니다: " + skill.id());
                }
            };
        });
    }

    private Map<String, String> skillNames(Predicate<SkillDefinition> filter) {
        Map<String, String> result = new LinkedHashMap<>();
        service.registry().all().stream().filter(filter).forEach(skill -> result.put(skill.id(), skill.name()));
        return result;
    }

    private SkillDefinition requireSkill(String id) {
        SkillDefinition skill = service.registry().get(id);
        if (skill == null) throw new IllegalArgumentException("없는 스킬입니다: " + id);
        return skill;
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) throw new IllegalStateException("plugin.yml에 명령어가 없습니다: " + name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }
}
