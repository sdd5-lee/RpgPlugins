package org.rpg.rpgCore;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.command.AdminCommand;
import org.rpg.rpgCore.command.CoreCommand;
import org.rpg.rpgCore.command.MailboxCommand;
import org.rpg.rpgCore.command.SettingsCommand;
import org.rpg.rpgCore.core.CombatTracker;
import org.rpg.rpgCore.core.CoreService;
import org.rpg.rpgCore.core.PlayerListener;
import org.rpg.rpgCore.core.WorldRules;
import org.rpg.rpgCore.guide.AdminGuide;
import org.rpg.rpgCore.hook.MoneyHook;
import org.rpg.rpgCore.hook.StatHook;
import org.rpg.rpgCore.hook.StatSettings;
import org.rpg.rpgCore.menu.ChatPrompt;
import org.rpg.rpgCore.menu.MenuListener;
import org.rpg.rpgCore.settings.ConfigFile;
import org.rpg.rpgCore.settings.EntryKind;
import org.rpg.rpgCore.settings.Fields;
import org.rpg.rpgCore.settings.SettingsPage;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Level;

/** 다른 RPG 모듈이 함께 쓰는 저장, 조건, 보상, 보관함, 창. */
public final class RpgCore extends JavaPlugin {

    private static final int SAVE_TICKS = 100;
    private static final int SECOND_TICKS = 20;
    private static final int DAY_TICKS = 24_000;
    private static final int DEFAULT_COMBAT_SECONDS = 10;

    private PlayerListener players;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        CombatTracker combat = new CombatTracker();
        try {
            players = new PlayerListener(this, getDataFolder().toPath(), combat);
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "저장 폴더를 만들지 못해 플러그인을 끕니다.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        CoreService service = players.service();
        // 다른 플러그인의 클래스를 쓰므로 있을 때만 불러온다
        if (getServer().getPluginManager().isPluginEnabled("RpgStat")) StatHook.register(service);
        else getLogger().warning("RpgStat이 없어서 레벨 조건과 스탯 포인트 보상을 쓸 수 없습니다.");
        if (getServer().getPluginManager().isPluginEnabled("EconomyCorePlugin")) MoneyHook.register(service);
        else getLogger().warning("EconomyCorePlugin이 없어서 돈 조건과 보상을 쓸 수 없습니다.");
        getServer().getServicesManager().register(RpgCoreApi.class, service, this, ServicePriority.Normal);

        getServer().getPluginManager().registerEvents(players, this);
        getServer().getPluginManager().registerEvents(combat, this);
        getServer().getPluginManager().registerEvents(new MenuListener(), this);
        getServer().getPluginManager().registerEvents(new ChatPrompt(), this);
        WorldRules rules = new WorldRules();
        getServer().getPluginManager().registerEvents(rules, this);

        Map<String, ConditionSet> conditions = new LinkedHashMap<>();
        Map<String, RewardSet> rewards = new LinkedHashMap<>();
        register("보관함", new MailboxCommand(this, service));
        register("코어관리", new CoreCommand(service, conditions, rewards));
        register("서버설정", new SettingsCommand(this, service));
        register("관리자", new AdminCommand(this, AdminGuide.load(this)));
        Bukkit.getOnlinePlayers().forEach(players::join);

        // 다른 모듈이 조건과 보상을 모두 등록한 뒤에 읽는다
        Bukkit.getScheduler().runTask(this, () -> {
            ConfigFile file = service.openConfig(getDataFolder().toPath().resolve("config.yml"), (yaml, problems) -> {
                int seconds = Math.max(0, yaml.getInt("combat.seconds", DEFAULT_COMBAT_SECONDS));
                boolean keepInventory = yaml.getBoolean("world.keep-inventory", true);
                boolean protectBlocks = yaml.getBoolean("world.protect-blocks", true);
                boolean noHunger = yaml.getBoolean("world.no-hunger", true);
                int mainTime = Math.clamp(yaml.getInt("world.main-time", WorldRules.NOON), WorldRules.FLOWING, DAY_TICKS - 1);
                Map<String, ConditionSet> nextConditions = readSets(yaml, "condition-sets", service::parseConditions, problems);
                Map<String, RewardSet> nextRewards = readSets(yaml, "reward-sets", service::parseRewards, problems);
                return () -> {
                    combat.setSeconds(seconds);
                    rules.set(keepInventory, protectBlocks, noHunger, mainTime);
                    replace(conditions, nextConditions);
                    replace(rewards, nextRewards);
                };
            });
            file.load(getLogger());
            service.registerSettings(SettingsPage.of(this, service, "공통, 월드 규칙, 보상 묶음", Material.CHEST, "rpgcore.admin", file, List.of(
                    Fields.integer("combat.seconds", "전투 시간(초)", DEFAULT_COMBAT_SECONDS, 0, 600, "마지막으로 때리거나 맞은 뒤", "전투 중으로 보는 시간입니다."),
                    Fields.toggle("world.keep-inventory", "인벤토리 세이브", true, "모든 월드에서 죽어도 아이템과", "경험치를 잃지 않습니다."),
                    Fields.toggle("world.protect-blocks", "블록 보호", true, "모든 월드에서 블록을 부수거나 놓지 못합니다.",
                            "크리에이티브 모드의 관리자는 할 수 있습니다."),
                    Fields.toggle("world.no-hunger", "배고픔 없애기", true, "배고픔이 닳지 않고, 배가 불러도", "체력이 저절로 차지 않습니다."),
                    Fields.integer("world.main-time", "미드가르드의 시간", WorldRules.NOON, WorldRules.FLOWING, DAY_TICKS - 1, "이 시간에 멈춰 둡니다. 6000이 한낮, 12000이 해질녘,", "18000이 한밤입니다. -1이면 낮과 밤이 흐릅니다."),
                    Fields.entrySets("reward-sets", "보상 묶음", EntryKind.REWARD, "/코어관리 보상 <유저> <묶음> 으로 줍니다."),
                    Fields.entrySets("condition-sets", "조건 묶음", EntryKind.CONDITION, "/코어관리 조건 <유저> <묶음> 으로 확인합니다.")),
                    "전투 시간, 인벤토리 세이브, 블록 보호,", "배고픔, 시간, 보상 묶음, 조건 묶음"));
            Plugin stat = getServer().getPluginManager().getPlugin("RpgStat");
            if (stat != null && stat.isEnabled()) StatSettings.register(stat, service);
        });
        Bukkit.getScheduler().runTaskTimer(this, rules::holdTime, SECOND_TICKS, SECOND_TICKS);
        Bukkit.getScheduler().runTaskTimer(this, players::saveDirty, SAVE_TICKS, SAVE_TICKS);
    }

    @Override
    public void onDisable() {
        MenuListener.closeAll(null);
        if (players != null) players.close();
    }

    private static <T> Map<String, T> readSets(ConfigurationSection yaml, String path, Function<List<?>, T> parser, Consumer<String> problems) {
        Map<String, T> result = new LinkedHashMap<>();
        ConfigurationSection section = yaml.getConfigurationSection(path);
        if (section == null) return result;
        for (String name : section.getKeys(false)) {
            try {
                result.put(name, parser.apply(section.getList(name)));
            } catch (IllegalArgumentException e) {
                problems.accept(path + "의 " + name + "을(를) 쓸 수 없습니다. " + e.getMessage());
            }
        }
        return result;
    }

    private static <T> void replace(Map<String, T> target, Map<String, T> next) {
        target.clear();
        target.putAll(next);
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) throw new IllegalStateException("plugin.yml에 명령어가 없습니다: " + name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }
}
