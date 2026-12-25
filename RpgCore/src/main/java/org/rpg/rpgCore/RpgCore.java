package org.rpg.rpgCore;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgCore.api.ConditionSet;
import org.rpg.rpgCore.api.RewardSet;
import org.rpg.rpgCore.api.RpgCoreApi;
import org.rpg.rpgCore.command.CoreCommand;
import org.rpg.rpgCore.command.MailboxCommand;
import org.rpg.rpgCore.core.CombatTracker;
import org.rpg.rpgCore.core.CoreService;
import org.rpg.rpgCore.core.PlayerListener;
import org.rpg.rpgCore.hook.MoneyHook;
import org.rpg.rpgCore.hook.StatHook;
import org.rpg.rpgCore.menu.MenuListener;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Level;

/** 다른 RPG 모듈이 함께 쓰는 저장, 조건, 보상, 보관함, 창. */
public final class RpgCore extends JavaPlugin {

    private static final int SAVE_TICKS = 100;

    private PlayerListener players;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        CombatTracker combat = new CombatTracker(Math.max(0, getConfig().getInt("combat.seconds", 10)));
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

        Map<String, ConditionSet> conditions = new LinkedHashMap<>();
        Map<String, RewardSet> rewards = new LinkedHashMap<>();
        register("보관함", new MailboxCommand(this, service));
        register("코어관리", new CoreCommand(service, conditions, rewards));
        Bukkit.getOnlinePlayers().forEach(players::join);

        // 다른 모듈이 조건과 보상을 모두 등록한 뒤에 읽는다
        Bukkit.getScheduler().runTask(this, () -> {
            readSets("condition-sets", conditions, service::parseConditions);
            readSets("reward-sets", rewards, service::parseRewards);
        });
        Bukkit.getScheduler().runTaskTimer(this, players::saveDirty, SAVE_TICKS, SAVE_TICKS);
    }

    @Override
    public void onDisable() {
        MenuListener.closeAll(null);
        if (players != null) players.close();
    }

    private <T> void readSets(String path, Map<String, T> target, Function<List<?>, T> parser) {
        ConfigurationSection section = getConfig().getConfigurationSection(path);
        if (section == null) return;
        for (String name : section.getKeys(false)) {
            try {
                target.put(name, parser.apply(section.getList(name)));
            } catch (IllegalArgumentException e) {
                getLogger().severe("config.yml의 " + path + "." + name + "을(를) 쓸 수 없습니다. " + e.getMessage());
            }
        }
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) throw new IllegalStateException("plugin.yml에 명령어가 없습니다: " + name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }
}
