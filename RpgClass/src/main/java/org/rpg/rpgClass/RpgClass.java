package org.rpg.rpgClass;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgClass.api.RpgClassApi;
import org.rpg.rpgClass.command.ClassAdminCommand;
import org.rpg.rpgClass.command.ClassCommand;
import org.rpg.rpgClass.command.WeaponCommand;
import org.rpg.rpgClass.core.ClassConfig;
import org.rpg.rpgClass.core.ClassDefinition;
import org.rpg.rpgClass.core.ClassService;
import org.rpg.rpgClass.core.Weapons;
import org.rpg.rpgClass.item.ChangeTicket;
import org.rpg.rpgClass.item.ItemWeapons;
import org.rpg.rpgClass.listener.PlayerListener;
import org.rpg.rpgCore.api.Condition;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.settings.EntryType;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgItem.api.RpgItemApi;
import org.rpg.rpgSkill.api.RpgSkillApi;
import org.rpg.rpgStat.api.RpgStatApi;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/** 직업 선택, 전직, 초월, 직업 보너스. */
public final class RpgClass extends JavaPlugin {

    private static final int SECOND = 20;

    private ClassService service;
    private RpgSkillApi skills;
    private ClassFiles files;

    @Override
    public void onEnable() {
        RpgStatApi stats = getServer().getServicesManager().load(RpgStatApi.class);
        RpgCoreApi core = getServer().getServicesManager().load(RpgCoreApi.class);
        skills = getServer().getServicesManager().load(RpgSkillApi.class);
        if (stats == null || core == null || skills == null) {
            getLogger().severe("RpgStat, RpgCore, RpgSkill 중 켜지지 않은 것이 있어 플러그인을 끕니다.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        ClassConfig config;
        try {
            config = readConfig();
        } catch (IOException | InvalidConfigurationException | IllegalArgumentException e) {
            getLogger().severe("설정이 잘못되어 플러그인을 끕니다. " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        ChangeTicket ticket = new ChangeTicket(this);
        RpgItemApi items = getServer().getPluginManager().isPluginEnabled("RpgItem")
                ? getServer().getServicesManager().load(RpgItemApi.class) : null;
        service = new ClassService(core, stats, ticket, items == null ? Weapons.NONE : new ItemWeapons(items), config, getLogger());
        core.registerItems(ChangeTicket.NAMESPACE, ticket);
        registerConditions(core);
        skills.setWeaponCheck(service::isClassWeapon);
        getServer().getServicesManager().register(RpgClassApi.class, service, this, ServicePriority.Normal);

        PlayerListener players = new PlayerListener(this, service, ticket);
        getServer().getPluginManager().registerEvents(players, this);
        register("직업", new ClassCommand(this, service));
        register("직업무기", new WeaponCommand(service));
        register("직업관리", new ClassAdminCommand(service, this::reload, player -> core.openSettings(player, getName())));
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new ClassExpansion(service, getDescription().getVersion()).register();
        }

        Bukkit.getOnlinePlayers().forEach(players::join);
        // 전직 조건은 다른 모듈이 모두 등록한 뒤에 읽는다
        Bukkit.getScheduler().runTask(this, () -> {
            files = new ClassFiles(this, core, service, items);
            files.load();
        });
        Bukkit.getScheduler().runTaskTimer(this, () -> Bukkit.getOnlinePlayers().forEach(service::refresh), SECOND, SECOND);
    }

    @Override
    public void onDisable() {
        if (service == null) return;
        skills.setWeaponCheck(null);
        Bukkit.getOnlinePlayers().forEach(service::quit);
    }

    // ==========================================
    // 설정
    // ==========================================

    private ClassConfig readConfig() throws IOException, InvalidConfigurationException {
        return new ClassConfig(readFile("config.yml"), readFile("classes.yml"));
    }

    /** 형식이 깨진 파일을 빈 설정으로 읽지 않도록 직접 읽는다. */
    private YamlConfiguration readFile(String name) throws IOException, InvalidConfigurationException {
        File file = new File(getDataFolder(), name);
        if (!file.exists()) saveResource(name, false);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.load(file);
        return yaml;
    }

    private String reload() {
        try {
            ClassConfig before = service.config();
            List<String> problems = files.reload();
            problems.forEach(getLogger()::warning);
            if (service.config() == before) return "§c설정이 잘못되어 그대로 두었습니다. " + String.join("\n§c", problems);
            String result = "직업 " + service.config().classes().size() + "개를 다시 읽었습니다.";
            return problems.isEmpty() ? result : result + "\n§c잘못된 곳이 있습니다. " + String.join("\n§c", problems);
        } catch (IllegalArgumentException e) {
            return "§c설정이 잘못되어 그대로 두었습니다. " + e.getMessage();
        }
    }

    // ==========================================
    // 다른 모듈
    // ==========================================

    private void registerConditions(RpgCoreApi core) {
        core.registerCondition(EntryType.of("class", "직업", Material.IRON_SWORD,
                Fields.choice("class", "직업", null, () -> ClassFiles.names(service))), entry -> {
            String id = entry.text("class");
            if (service.config().get(id) == null) throw new IllegalArgumentException("없는 직업입니다: " + id);
            return condition(player -> id.equals(service.getClassId(player)), player -> {
                ClassDefinition wanted = service.config().get(id);
                ClassDefinition current = service.definition(player);
                return "직업 " + (wanted == null ? id : wanted.name()) + " (지금 " + (current == null ? "없음" : current.name()) + ")";
            });
        });
        core.registerCondition(EntryType.of("class-stage", "전직 단계", Material.NETHER_STAR,
                Fields.integer("min", "최소 단계", 1, 1, 20, "1이면 직업을 고르기만 하면 됩니다.")), entry -> {
            int min = entry.amount("min", 1);
            if (min > service.config().maxStage()) throw new IllegalArgumentException("없는 단계입니다: " + min);
            return condition(player -> service.getStage(player) >= min,
                    player -> min == 1 ? "직업을 고름" : min + "차 전직 (지금 " + service.getStage(player) + "차)");
        });
    }

    private static Condition condition(Predicate<Player> test, Function<Player, String> description) {
        return new Condition() {
            @Override
            public boolean test(Player player) {
                return test.test(player);
            }

            @Override
            public String describe(Player player) {
                return description.apply(player);
            }
        };
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) throw new IllegalStateException("plugin.yml에 명령어가 없습니다: " + name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }
}
