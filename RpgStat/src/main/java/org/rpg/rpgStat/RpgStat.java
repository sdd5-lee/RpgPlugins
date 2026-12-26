package org.rpg.rpgStat;

import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.rpg.rpgStat.api.BuffView;
import org.rpg.rpgStat.api.RpgStatApi;
import org.rpg.rpgStat.buff.BuffRegistry;
import org.rpg.rpgStat.command.BuffCommand;
import org.rpg.rpgStat.command.StatAdminCommand;
import org.rpg.rpgStat.command.StatCommand;
import org.rpg.rpgStat.core.Settings;
import org.rpg.rpgStat.core.StatService;
import org.rpg.rpgStat.gui.StatGui;
import org.rpg.rpgStat.gui.StatItems;
import org.rpg.rpgStat.listener.BossRuleListener;
import org.rpg.rpgStat.listener.DamageListener;
import org.rpg.rpgStat.listener.PlayerListener;
import org.rpg.rpgStat.listener.VanillaEquipment;
import org.rpg.rpgStat.player.PlayerDataStore;

import java.io.IOException;
import java.util.List;
import java.util.logging.Level;
import java.util.stream.Collectors;

public final class RpgStat extends JavaPlugin {

    private static final int CONFIG_VERSION = 2;
    private static final int BUFF_TICKS = 2;
    private static final int EQUIPMENT_TICKS = 5;
    private static final int SECOND = 20;
    private static final int SAVE_TICKS = 5 * SECOND;

    private StatService service;
    private PlayerDataStore store;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        // 기본값과 섞이지 않게 파일에 실제로 적힌 값만 본다
        if (!getConfig().contains("config-version", true) || getConfig().getInt("config-version") < CONFIG_VERSION) {
            getLogger().warning("config.yml이 예전 버전입니다. 스탯 수치가 계획서와 다를 수 있으니, 파일을 지우고 다시 켜서 새로 만들어 주세요.");
        }
        Settings settings = new Settings(getConfig(), getLogger()::warning);
        BuffRegistry buffs = new BuffRegistry(getConfig().getConfigurationSection("buffs"), getLogger()::warning);
        try {
            store = new PlayerDataStore(getDataFolder().toPath().resolve("players"), settings.levels, getLogger());
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "유저 저장 폴더를 만들지 못해 플러그인을 끕니다.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        service = new StatService(this, settings, buffs, store);
        getServer().getServicesManager().register(RpgStatApi.class, service, this, ServicePriority.Normal);

        StatItems items = new StatItems(this, () -> service.settings().adjustAmount);
        StatGui gui = new StatGui(service, items);
        VanillaEquipment equipment = new VanillaEquipment(service);
        PlayerListener playerListener = new PlayerListener(this, service, store, equipment);
        getServer().getPluginManager().registerEvents(playerListener, this);
        DamageListener damageListener = new DamageListener(this, service, equipment);
        getServer().getPluginManager().registerEvents(damageListener, this);
        damageListener.trackSwings();
        getServer().getPluginManager().registerEvents(gui, this);
        getServer().getPluginManager().registerEvents(new BossRuleListener(service), this);

        register("스탯", new StatCommand(service, gui));
        register("스탯관리", new StatAdminCommand(service, items));
        register("버프", new BuffCommand(service));

        Bukkit.getOnlinePlayers().forEach(playerListener::join);

        Bukkit.getScheduler().runTaskTimer(this, () -> service.tickBuffs(BUFF_TICKS), BUFF_TICKS, BUFF_TICKS);
        // 장비가 바뀐 것을 알려 주는 이벤트가 Spigot API에 없어서 짧은 간격으로 비교한다
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (service.hasOwnStats(player)) equipment.refresh(player);
            }
        }, EQUIPMENT_TICKS, EQUIPMENT_TICKS);
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            service.regenerate();
            Bukkit.getOnlinePlayers().forEach(service::tickBossRules);
            // RpgHud가 있으면 거기서 체력바와 함께 그린다
            if (service.settings().buffActionBar && !Bukkit.getPluginManager().isPluginEnabled("RpgHud")) Bukkit.getOnlinePlayers().forEach(this::showBuffs);
        }, SECOND, SECOND);
        Bukkit.getScheduler().runTaskTimer(this, service::saveDirty, SAVE_TICKS, SAVE_TICKS);
    }

    @Override
    public void onDisable() {
        if (service != null) {
            Bukkit.getOnlinePlayers().forEach(service::quit);
            service.clearAllAttributes();
        }
        if (store != null) store.close();
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) throw new IllegalStateException("plugin.yml에 명령어가 없습니다: " + name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    private void showBuffs(Player player) {
        if (!service.hasOwnStats(player)) return;
        List<BuffView> buffs = service.getBuffs(player);
        if (buffs.isEmpty()) return;
        String text = buffs.stream()
                .map(buff -> buff.persistent()
                        ? "§4" + buff.displayName() + (buff.potionLimit() < 0 ? "" : " §f물약 " + buff.potionsUsed() + "/" + buff.potionLimit())
                        : (buff.harmful() ? "§c" : "§a") + buff.displayName() + " " + "I".repeat(buff.tier())
                                + " §f" + (buff.remainingTicks() + SECOND - 1) / SECOND + "초")
                .collect(Collectors.joining(" §7| "));
        player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacy(text));
    }
}
