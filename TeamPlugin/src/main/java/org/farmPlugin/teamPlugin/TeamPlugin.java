package org.farmPlugin.teamPlugin;

import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.farmPlugin.teamPlugin.api.PartyApi;
import org.farmPlugin.teamPlugin.command.PartyChatCommand;
import org.farmPlugin.teamPlugin.command.PartyCommand;
import org.farmPlugin.teamPlugin.finder.FinderMenus;
import org.farmPlugin.teamPlugin.menu.MenuListener;
import org.farmPlugin.teamPlugin.party.PartyService;
import org.farmPlugin.teamPlugin.party.PartySettings;
import org.farmPlugin.teamPlugin.party.PartyStore;
import org.farmPlugin.teamPlugin.sidebar.PartySidebar;

import java.io.IOException;
import java.util.logging.Level;

/** 파티 플러그인. 다른 모듈은 ServicesManager의 PartyApi로 쓴다. */
public final class TeamPlugin extends JavaPlugin {

    private static final long SECOND_TICKS = 20;
    private static final long SAVE_TICKS = 5 * SECOND_TICKS;
    private static final long SIDEBAR_TICKS = SECOND_TICKS / 2;

    private PartyService service;
    private PartyStore store;
    private PartySidebar sidebar;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        ConfigReader config = new ConfigReader(getConfig(), getLogger());
        PartySettings settings = config.settings();
        store = new PartyStore(getDataFolder().toPath().resolve("parties.yml"), getLogger());
        service = new PartyService(settings, System::currentTimeMillis, new PartyAnnouncer(settings.maxSize()));
        config.targets(settings.maxSize()).forEach(service::addTarget);
        try {
            service.restore(store.load());
        } catch (IOException e) {
            // 깨진 파일을 옮기지도 못했다. 계속하면 원본을 덮어쓰므로 켜지 않는다.
            getLogger().log(Level.SEVERE, "파티 파일을 읽지도 옮기지도 못해 플러그인을 끕니다.", e);
            service = null;
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        for (Player player : Bukkit.getOnlinePlayers()) service.connected(player.getUniqueId(), player.getName());

        sidebar = new PartySidebar(service, config.sidebarEnabled());
        PartyActions actions = new PartyActions(service);
        FinderMenus finder = new FinderMenus(service, actions);
        getServer().getPluginManager().registerEvents(new ConnectionListener(service, sidebar), this);
        getServer().getPluginManager().registerEvents(new MenuListener(this), this);
        register("파티", new PartyCommand(service, actions, finder));
        register("파티채팅", new PartyChatCommand(service));
        getServer().getServicesManager().register(PartyApi.class, new PartyApiImpl(service), this, ServicePriority.Normal);

        Bukkit.getScheduler().runTaskTimer(this, service::tick, SECOND_TICKS, SECOND_TICKS);
        Bukkit.getScheduler().runTaskTimer(this, this::saveIfChanged, SAVE_TICKS, SAVE_TICKS);
        Bukkit.getScheduler().runTaskTimer(this, sidebar::update, SIDEBAR_TICKS, SIDEBAR_TICKS);

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            TeamExpansion expansion = new TeamExpansion(service, getDescription().getVersion());
            expansion.register();
            Bukkit.getScheduler().runTaskTimer(this, expansion::refresh, 1, SECOND_TICKS);
        }
    }

    @Override
    public void onDisable() {
        MenuListener.closeAll();
        if (sidebar != null) sidebar.clear();
        if (service != null) saveIfChanged();
        if (store != null) store.close();
    }

    private void saveIfChanged() {
        if (service.takeDirty()) store.save(service.snapshot());
    }

    private void register(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) throw new IllegalStateException("plugin.yml에 명령어가 없습니다: " + name);
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }
}
